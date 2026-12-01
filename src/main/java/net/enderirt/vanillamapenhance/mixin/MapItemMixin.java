package net.enderirt.vanillamapenhance.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.enderirt.vanillamapenhance.height.MapHeightTile;
import net.enderirt.vanillamapenhance.map.MapColorEnhancer;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.map.MapSlopeShading;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the active map color profile and 2D slope shading inside vanilla {@link MapItem#update},
 * and records the surface height of every written scale-0 pixel into {@link MapHeightTile}.
 *
 * <p>Injection points, in the order vanilla reaches them for each map pixel (verified against 26.3):
 * <ol>
 *   <li>{@code DimensionType.hasCeiling()} ordinal 1: first call inside the pixel loop, used as the
 *       "new pixel" marker to reset per-pixel state.</li>
 *   <li>{@code LevelChunk.getBlockState} ordinal 0: each block of the downward surface scan
 *       (ordinal 1 is the water-depth loop).</li>
 *   <li>{@code BlockState.getMapColor} ordinal 2: surface scan loop condition ({@code == NONE}).
 *       Ordinals 0 and 1 are the dirt/stone noise of ceiling dimensions.</li>
 *   <li>{@code BlockState.getMapColor} ordinal 3: color of the found surface block, added to the multiset.</li>
 *   <li>{@code GETSTATIC MapColor.WATER} (single use): the {@code color == WATER} depth-shading check.</li>
 *   <li>{@code MapColor.getPackedId}: final brightness of the pixel.</li>
 * </ol>
 *
 * <p>Color override rules adapted from {@code MapItemMixin} and {@code BlocksMixin} in
 * Jab's Fixed Minecraft ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
@Mixin(MapItem.class)
public abstract class MapItemMixin {
    @Unique
    private static final ThreadLocal<MapSlopeShading.HeightColumnCache> VME_HEIGHT_CACHE =
            ThreadLocal.withInitial(MapSlopeShading.HeightColumnCache::new);

    @Unique
    private static final ThreadLocal<BlockPos.MutableBlockPos> VME_SCRATCH_POS =
            ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    @Inject(method = "update", at = @At("HEAD"))
    private void vme$initUpdateScratch(
            Level level,
            Entity entity,
            MapItemSavedData mapData,
            CallbackInfo ci,
            @Share("vme_height_cache") LocalRef<MapSlopeShading.HeightColumnCache> heightCache,
            @Share("vme_scratch_pos") LocalRef<BlockPos.MutableBlockPos> scratchPos,
            @Share("vme_height_tile") LocalRef<MapHeightTile> heightTile
    ) {
        // Heights are kept for book-sized tiles only; ceiling dimensions have no meaningful surface
        if (level instanceof ServerLevel serverLevel
                && !level.dimensionType().hasCeiling()
                && mapData.scale == MapGridMath.MAX_DETAIL_SCALE) {
            heightTile.set(MapHeightTile.getOrCreate(
                    serverLevel.getServer(),
                    mapData.dimension,
                    MapGridMath.toGridCoord(mapData.centerX),
                    MapGridMath.toGridCoord(mapData.centerZ)
            ));
        } else {
            heightTile.set(null);
        }
        if (!level.dimensionType().hasCeiling()) {
            MapSlopeShading.HeightColumnCache cache = VME_HEIGHT_CACHE.get();
            cache.reset();
            heightCache.set(cache);
            scratchPos.set(VME_SCRATCH_POS.get());
        } else {
            heightCache.set(null);
            scratchPos.set(null);
        }
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void vme$finishHeightTile(
            Level level,
            Entity entity,
            MapItemSavedData mapData,
            CallbackInfo ci,
            @Share("vme_height_tile") LocalRef<MapHeightTile> heightTile
    ) {
        MapHeightTile tile = heightTile.get();
        if (tile != null) {
            tile.finishUpdate();
        }
    }

    /** Point 1: a new pixel starts, clear the state collected for the previous one. */
    @ModifyExpressionValue(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/dimension/DimensionType;hasCeiling()Z",
                    ordinal = 1
            )
    )
    private boolean vme$resetPixelState(
            boolean original,
            @Share("vme_brightness") LocalRef<MapColor.Brightness> forcedBrightness,
            @Share("vme_darken_steps") LocalIntRef darkenSteps,
            @Share("vme_slope_brightness") LocalRef<MapColor.Brightness> slopeBrightness,
            @Share("vme_pixel_index") LocalIntRef pixelIndex
    ) {
        forcedBrightness.set(null);
        darkenSteps.set(0);
        slopeBrightness.set(null);
        pixelIndex.set(-1);
        return original;
    }

    /** Point 2: remember a forced brightness (tinted glass, lit copper bulb) met during the scan. */
    @ModifyExpressionValue(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
                    ordinal = 0
            )
    )
    private BlockState vme$captureForcedBrightness(
            BlockState original,
            @Share("vme_brightness") LocalRef<MapColor.Brightness> forcedBrightness
    ) {
        if (MapRenderMode.current() == MapRenderMode.VANILLA) {
            return original;
        }
        MapColor.Brightness detected = MapColorEnhancer.brightnessOverride(original);
        if (detected != null) {
            forcedBrightness.set(detected);
        }
        return original;
    }

    /** Point 3: skip ground cover, reveal vanilla-transparent blocks that have a color rule. */
    @WrapOperation(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getMapColor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/MapColor;",
                    ordinal = 2
            )
    )
    private MapColor vme$resolveScanMapColor(
            BlockState instance,
            BlockGetter blockGetter,
            BlockPos pos,
            Operation<MapColor> original
    ) {
        MapColor base = original.call(instance, blockGetter, pos);
        if (MapRenderMode.current() == MapRenderMode.VANILLA) {
            return base;
        }
        return MapColorEnhancer.resolveScanMapColor(instance, base);
    }

    /** Point 4: apply block and biome color rules to the surface block. */
    @WrapOperation(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getMapColor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/MapColor;",
                    ordinal = 3
            )
    )
    private MapColor vme$resolveSurfaceColor(
            BlockState instance,
            BlockGetter blockGetter,
            BlockPos pos,
            Operation<MapColor> original,
            @Local(argsOnly = true) Level level,
            @Share("vme_darken_steps") LocalIntRef darkenSteps
    ) {
        MapColor fallback = original.call(instance, blockGetter, pos);
        if (MapRenderMode.current() == MapRenderMode.VANILLA) {
            return fallback;
        }
        Holder<Biome> biome = MapColorEnhancer.needsBiome(instance) ? level.getBiome(pos) : null;
        darkenSteps.set(Math.max(darkenSteps.get(), MapColorEnhancer.darkenSteps(instance, biome)));
        return MapColorEnhancer.resolveColor(instance, biome, fallback);
    }

    /**
     * Point 5: compute 2D slope / 4-band water brightness for this pixel, and let water recolored
     * by biome rules still pass vanilla's {@code color == WATER} depth check.
     */
    @ModifyExpressionValue(
            method = "update",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/world/level/material/MapColor;WATER:Lnet/minecraft/world/level/material/MapColor;",
                    opcode = Opcodes.GETSTATIC
            )
    )
    private MapColor vme$computeShadingAndAllowBiomeWater(
            MapColor original,
            @Local(argsOnly = true) Level level,
            @Local(name = "scale") int scaleFactor,
            @Local(name = "imgX") int px,
            @Local(name = "previousAverageAreaHeight") double prevNorthHeight,
            @Local(name = "imgY") int pz,
            @Local(name = "averagingAreaMinX") int worldX,
            @Local(name = "averagingAreaMinZ") int worldZ,
            @Local(name = "waterDepth") int waterDepth,
            @Local(name = "averageAreaHeight") double currentHeight,
            @Local(name = "color") MapColor color,
            @Share("vme_height_cache") LocalRef<MapSlopeShading.HeightColumnCache> heightCacheRef,
            @Share("vme_scratch_pos") LocalRef<BlockPos.MutableBlockPos> scratchPos,
            @Share("vme_slope_brightness") LocalRef<MapColor.Brightness> slopeBrightness,
            @Share("vme_pixel_index") LocalIntRef pixelIndex,
            @Share("vme_pixel_height") LocalIntRef pixelHeight
    ) {
        // Remember this pixel's surface Y; point 6 commits it only if vanilla writes the pixel color
        if (px >= 0 && px < MapGridMath.TILE_SIZE && pz >= 0 && pz < MapGridMath.TILE_SIZE) {
            pixelIndex.set(pz * MapGridMath.TILE_SIZE + px);
            pixelHeight.set((int) Math.round(currentHeight));
        } else {
            pixelIndex.set(-1);
        }
        if (MapRenderMode.current() == MapRenderMode.VANILLA) {
            return original;
        }
        MapSlopeShading.HeightColumnCache heightCache = heightCacheRef.get();
        if (MapColorEnhancer.isSlopeShadingEnabled() && heightCache != null) {
            if (waterDepth > 0 || color == MapColor.WATER) {
                slopeBrightness.set(MapSlopeShading.resolveWaterBrightness(waterDepth, px, pz));
            } else if (pz >= 0) {
                BlockPos.MutableBlockPos mutablePos = scratchPos.get();

                double northHeight = heightCache.hasConsecutiveNorth(px, pz)
                        ? prevNorthHeight
                        : MapSlopeShading.sampleAverageSurfaceHeight(level, worldX, worldZ - scaleFactor, scaleFactor, mutablePos);
                double cachedWest = heightCache.getCachedWestHeight(px, pz);
                double westHeight = Double.isNaN(cachedWest)
                        ? MapSlopeShading.sampleAverageSurfaceHeight(level, worldX - scaleFactor, worldZ, scaleFactor, mutablePos)
                        : cachedWest;

                slopeBrightness.set(
                        MapSlopeShading.resolveLandSlopeBrightness(currentHeight, northHeight, westHeight, scaleFactor)
                );
            }
            heightCache.recordHeight(px, pz, currentHeight);
        }

        return MapColorEnhancer.resolveWaterCheckColor(waterDepth, color, original);
    }

    /**
     * Point 6: final brightness = forced brightness, else (slope or vanilla brightness) darkened by biome rules.
     * Vanilla only reaches this call for pixels it writes, so the height recorded here matches the color.
     */
    @ModifyArg(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/material/MapColor;getPackedId(Lnet/minecraft/world/level/material/MapColor$Brightness;)B"
            )
    )
    private MapColor.Brightness vme$applyBrightness(
            MapColor.Brightness brightness,
            @Share("vme_brightness") LocalRef<MapColor.Brightness> forcedBrightness,
            @Share("vme_darken_steps") LocalIntRef darkenSteps,
            @Share("vme_slope_brightness") LocalRef<MapColor.Brightness> slopeBrightness,
            @Share("vme_height_tile") LocalRef<MapHeightTile> heightTile,
            @Share("vme_pixel_index") LocalIntRef pixelIndex,
            @Share("vme_pixel_height") LocalIntRef pixelHeight
    ) {
        MapHeightTile tile = heightTile.get();
        if (tile != null && pixelIndex.get() >= 0) {
            tile.record(pixelIndex.get(), pixelHeight.get());
        }
        if (MapRenderMode.current() == MapRenderMode.VANILLA) {
            return brightness;
        }
        MapColor.Brightness base = slopeBrightness.get() != null ? slopeBrightness.get() : brightness;
        return MapColorEnhancer.resolveBrightness(base, forcedBrightness.get(), darkenSteps.get());
    }
}
