package net.enderirt.vanillamapenhance.mapbook;

import net.enderirt.vanillamapenhance.height.MapHeightTile;
import net.enderirt.vanillamapenhance.map.MapColorEnhancer;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.map.MapSlopeShading;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * Throttled server-side tile repainter for {@code /vme repaint} and shared scale-0 renderer.
 *
 * <p>Repaints only already-explored pixels ({@code colors[i] != 0}) when invoked by
 * {@code /vme repaint}, so players can switch between {@code Vanilla Enhance} and
 * {@code Pure Vanilla} (or edit {@code colors.json}) without revisiting every chunk on foot.
 */
public final class MapTileRepainter {
    private static final int TICKS_PER_TILE = 2;

    private static final Queue<RepaintTask> QUEUE = new ArrayDeque<>();
    private static final Set<RepaintTask> PENDING = new HashSet<>();
    private static final Map<UUID, BatchProgress> PROGRESS = new HashMap<>();
    private static int tickCooldown = 0;

    private MapTileRepainter() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MapTileRepainter::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            QUEUE.clear();
            PENDING.clear();
            PROGRESS.clear();
            tickCooldown = 0;
        });
    }

    /**
     * Queues all unlocked, explored tiles in the player's current dimension for repainting.
     *
     * @return number of tiles newly queued
     */
    public static int enqueueBook(ServerPlayer player, int bookId, MapRenderMode mode) {
        if (bookId < 0) {
            return 0;
        }
        MinecraftServer server = player.level().getServer();
        MapBookState state = MapBookStateManager.INSTANCE.getServerState(server, bookId);
        if (state == null) {
            return 0;
        }

        List<MapTileEntry> entries = MapBookTiles.inDimension(state, player.level());
        int queued = 0;
        ResourceKey<Level> dimension = player.level().dimension();
        UUID playerUuid = player.getUUID();

        for (MapTileEntry entry : entries) {
            MapItemSavedData data = entry.data();
            if (data.locked || data.scale != MapGridMath.MAX_DETAIL_SCALE || !hasExploredPixels(data)) {
                continue;
            }
            RepaintTask task = new RepaintTask(playerUuid, dimension, bookId, entry.id(), mode);
            if (PENDING.add(task)) {
                QUEUE.add(task);
                queued++;
            }
        }

        if (queued > 0) {
            BatchProgress progress = PROGRESS.computeIfAbsent(playerUuid, k -> new BatchProgress());
            progress.total += queued;
        }
        return queued;
    }

    private static void tick(MinecraftServer server) {
        if (QUEUE.isEmpty()) {
            tickCooldown = 0;
            return;
        }
        if (tickCooldown > 0) {
            tickCooldown--;
            return;
        }
        RepaintTask task = QUEUE.poll();
        if (task == null) {
            return;
        }
        PENDING.remove(task);
        tickCooldown = TICKS_PER_TILE - 1;

        repaintTile(server, task);
    }

    private static void repaintTile(MinecraftServer server, RepaintTask task) {
        ServerLevel level = server.getLevel(task.dimension());
        ServerPlayer player = server.getPlayerList().getPlayer(task.playerUuid());

        if (level != null) {
            MapItemSavedData mapData = level.getMapData(task.mapId());
            if (mapData != null && !mapData.locked && mapData.scale == MapGridMath.MAX_DETAIL_SCALE) {
                renderScaleZeroTile(level, mapData, task.renderMode(), true);
                if (player != null) {
                    MapBookSync.sendTileUpdate(player, task.mapId(), mapData);
                }
            }
        }

        BatchProgress progress = PROGRESS.get(task.playerUuid());
        if (progress != null) {
            progress.done++;
            if (player != null) {
                if (progress.done >= progress.total) {
                    player.sendSystemMessage(
                            Component.translatable("commands.vanilla_map_enhance.repaint.done", progress.total)
                                    .withStyle(ChatFormatting.GREEN),
                            true
                    );
                    PROGRESS.remove(task.playerUuid());
                } else {
                    player.sendSystemMessage(
                            Component.translatable("commands.vanilla_map_enhance.repaint.progress", progress.done, progress.total)
                                    .withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
            } else if (progress.done >= progress.total) {
                PROGRESS.remove(task.playerUuid());
            }
        }
    }

    /**
     * Renders a scale-0 map tile using either {@link MapRenderMode#ENHANCED} or {@link MapRenderMode#VANILLA}
     * rules, and keeps {@link MapHeightTile} synchronized in non-ceiling dimensions.
     *
     * @param onlyExplored if {@code true}, only repaints pixels with {@code colors[i] != 0}
     *                     so unexplored areas remain untouched and no unexplored chunks are generated
     * @return number of pixels written
     */
    public static int renderScaleZeroTile(
            ServerLevel level,
            MapItemSavedData mapData,
            MapRenderMode mode,
            boolean onlyExplored
    ) {
        int minWorldX = mapData.centerX - MapGridMath.TILE_HALF;
        int minWorldZ = mapData.centerZ - MapGridMath.TILE_HALF;
        int minY = level.getMinY();
        boolean hasCeiling = level.dimensionType().hasCeiling();
        boolean vanilla = mode == MapRenderMode.VANILLA;
        boolean useSlopeShading = !vanilla && MapColorEnhancer.isSlopeShadingEnabled();

        MapHeightTile heightTile = !hasCeiling
                ? MapHeightTile.getOrCreate(
                        level.getServer(),
                        mapData.dimension,
                        MapGridMath.toGridCoord(mapData.centerX),
                        MapGridMath.toGridCoord(mapData.centerZ)
                )
                : null;

        MapSlopeShading.HeightColumnCache heightCache = useSlopeShading ? new MapSlopeShading.HeightColumnCache() : null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos belowPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();
        int updatedPixels = 0;

        for (int px = 0; px < MapGridMath.TILE_SIZE; px++) {
            int worldX = minWorldX + px;
            double prevNorthHeight = Double.NaN;

            for (int pz = -1; pz < MapGridMath.TILE_SIZE; pz++) {
                if (onlyExplored) {
                    if (pz >= 0) {
                        if (mapData.colors[pz * MapGridMath.TILE_SIZE + px] == 0) {
                            prevNorthHeight = Double.NaN;
                            continue;
                        }
                    } else if (mapData.colors[px] == 0) {
                        // Row pz == -1 is only needed to shade pixel (px, 0)
                        prevNorthHeight = Double.NaN;
                        continue;
                    }
                }

                int worldZ = minWorldZ + pz;
                LevelChunk chunk = level.getChunk(worldX >> 4, worldZ >> 4);
                if (chunk.isEmpty()) {
                    prevNorthHeight = Double.NaN;
                    continue;
                }

                if (hasCeiling) {
                    int noise = worldX + worldZ * 231871;
                    noise = noise * noise * 31287121 + noise * 11;
                    MapColor color = ((noise >> 20) & 1) == 0
                            ? Blocks.DIRT.defaultBlockState().getMapColor(level, BlockPos.ZERO)
                            : Blocks.STONE.defaultBlockState().getMapColor(level, BlockPos.ZERO);
                    if (pz >= 0) {
                        mapData.updateColor(px, pz, color.getPackedId(MapColor.Brightness.NORMAL));
                        updatedPixels++;
                    }
                    continue;
                }

                int waterDepth = 0;
                MapColor.Brightness forcedBrightness = null;

                pos.set(worldX, 0, worldZ);
                int columnY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, worldX, worldZ) + 1;
                BlockState surfaceState;
                if (columnY > minY) {
                    do {
                        columnY--;
                        pos.setY(columnY);
                        surfaceState = chunk.getBlockState(pos);
                        if (!vanilla) {
                            MapColor.Brightness detected = MapColorEnhancer.brightnessOverride(surfaceState);
                            if (detected != null) {
                                forcedBrightness = detected;
                            }
                        }
                    } while (resolveScanColor(level, pos, surfaceState, vanilla) == MapColor.NONE && columnY > minY);

                    if (columnY > minY && !surfaceState.getFluidState().isEmpty()) {
                        int solidY = columnY - 1;
                        belowPos.set(pos);
                        BlockState belowBlock;
                        do {
                            belowPos.setY(solidY--);
                            belowBlock = chunk.getBlockState(belowPos);
                            waterDepth++;
                        } while (solidY > minY && !belowBlock.getFluidState().isEmpty());
                        surfaceState = resolveFluidSurfaceState(level, surfaceState, pos);
                    }
                } else {
                    surfaceState = Blocks.BEDROCK.defaultBlockState();
                }

                mapData.checkBanners(level, worldX, worldZ);

                MapColor fallbackColor = surfaceState.getMapColor(level, pos);
                MapColor color;
                int darkenSteps = 0;
                if (vanilla) {
                    color = fallbackColor;
                } else {
                    Holder<Biome> biome = MapColorEnhancer.needsBiome(surfaceState) ? level.getBiome(pos) : null;
                    darkenSteps = MapColorEnhancer.darkenSteps(surfaceState, biome);
                    color = MapColorEnhancer.resolveColor(surfaceState, biome, fallbackColor);
                }

                double currentHeight = columnY;
                MapColor.Brightness baseBrightness;
                if (useSlopeShading) {
                    if (waterDepth > 0 || color == MapColor.WATER) {
                        baseBrightness = MapSlopeShading.resolveWaterBrightness(waterDepth, px, pz);
                    } else if (pz >= 0) {
                        double northHeight = heightCache.hasConsecutiveNorth(px, pz)
                                ? prevNorthHeight
                                : MapSlopeShading.sampleAverageSurfaceHeight(level, worldX, worldZ - 1, 1, scratchPos);
                        double cachedWest = heightCache.getCachedWestHeight(px, pz);
                        double westHeight = Double.isNaN(cachedWest)
                                ? MapSlopeShading.sampleAverageSurfaceHeight(level, worldX - 1, worldZ, 1, scratchPos)
                                : cachedWest;
                        baseBrightness = MapSlopeShading.resolveLandSlopeBrightness(currentHeight, northHeight, westHeight, 1);
                    } else {
                        baseBrightness = MapColor.Brightness.NORMAL;
                    }
                    heightCache.recordHeight(px, pz, currentHeight);
                } else {
                    baseBrightness = resolveVanillaBrightness(color, waterDepth, currentHeight, prevNorthHeight, px, pz, vanilla);
                }
                prevNorthHeight = currentHeight;

                if (pz >= 0) {
                    MapColor.Brightness finalBrightness = vanilla
                            ? baseBrightness
                            : MapColorEnhancer.resolveBrightness(baseBrightness, forcedBrightness, darkenSteps);
                    mapData.updateColor(px, pz, color.getPackedId(finalBrightness));
                    if (heightTile != null) {
                        heightTile.record(pz * MapGridMath.TILE_SIZE + px, columnY);
                    }
                    updatedPixels++;
                }
            }
        }

        if (heightTile != null) {
            heightTile.finishUpdate();
        }
        return updatedPixels;
    }

    private static MapColor resolveScanColor(ServerLevel level, BlockPos pos, BlockState state, boolean vanilla) {
        MapColor base = state.getMapColor(level, pos);
        return vanilla ? base : MapColorEnhancer.resolveScanMapColor(state, base);
    }

    private static MapColor.Brightness resolveVanillaBrightness(
            MapColor color,
            int waterDepth,
            double currentHeight,
            double prevNorthHeight,
            int px,
            int pz,
            boolean vanilla
    ) {
        boolean isWater = vanilla ? color == MapColor.WATER : (waterDepth > 0 || color == MapColor.WATER);
        if (isWater) {
            double depthMetric = (double) waterDepth * 0.1 + (double) ((px + pz) & 1) * 0.2;
            if (depthMetric < 0.5) {
                return MapColor.Brightness.HIGH;
            }
            if (depthMetric > 0.9) {
                return MapColor.Brightness.LOW;
            }
            return MapColor.Brightness.NORMAL;
        }
        double north = Double.isNaN(prevNorthHeight) ? currentHeight : prevNorthHeight;
        double slopeMetric = (currentHeight - north) * 4.0 / 5.0 + ((double) ((px + pz) & 1) - 0.5) * 0.4;
        if (slopeMetric > 0.6) {
            return MapColor.Brightness.HIGH;
        }
        if (slopeMetric < -0.6) {
            return MapColor.Brightness.LOW;
        }
        return MapColor.Brightness.NORMAL;
    }

    private static boolean hasExploredPixels(MapItemSavedData data) {
        for (byte b : data.colors) {
            if (b != 0) {
                return true;
            }
        }
        return false;
    }

    private static BlockState resolveFluidSurfaceState(Level level, BlockState state, BlockPos pos) {
        FluidState fluidState = state.getFluidState();
        if (!fluidState.isEmpty() && !state.isFaceSturdy(level, pos, Direction.UP)) {
            return fluidState.createLegacyBlock();
        }
        return state;
    }

    private static final class BatchProgress {
        int total;
        int done;
    }

    private record RepaintTask(
            UUID playerUuid,
            ResourceKey<Level> dimension,
            int bookId,
            MapId mapId,
            MapRenderMode renderMode
    ) {
    }
}
