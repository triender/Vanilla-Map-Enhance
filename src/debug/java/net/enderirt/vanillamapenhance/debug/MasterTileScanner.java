package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.map.MapColorEnhancer;
import net.enderirt.vanillamapenhance.map.MapSlopeShading;
import net.enderirt.vanillamapenhance.mapbook.MapBookState;
import net.enderirt.vanillamapenhance.mapbook.MapBookStateManager;
import net.enderirt.vanillamapenhance.mapbook.MapBookSync;
import net.enderirt.vanillamapenhance.mapbook.MapBookTiles;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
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
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * Throttled server-side tile scanner (1 tile per tick) used by the Master Map Book
 * paint-to-load feature and {@code /vme_debug rescan}.
 *
 * <p>Renders a full scale-0 tile at once, loading chunks as needed, with the same
 * {@link MapColorEnhancer} rules and {@link MapSlopeShading} as the {@code MapItemMixin} path.
 * Keep the two in sync when changing the shading pipeline.
 */
public final class MasterTileScanner {
    private static final Queue<ScanTask> QUEUE = new ArrayDeque<>();
    private static final Set<ScanTask> PENDING = new HashSet<>();

    private MasterTileScanner() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MasterTileScanner::tick);
    }

    public static void enqueue(ServerPlayer player, int bookId, int gridX, int gridZ) {
        if (bookId < 0) {
            return;
        }
        ScanTask task = new ScanTask(player.getUUID(), player.level().dimension(), bookId, gridX, gridZ);
        if (PENDING.add(task)) {
            QUEUE.add(task);
        }
    }

    private static void tick(MinecraftServer server) {
        ScanTask task = QUEUE.poll();
        if (task == null) {
            return;
        }
        PENDING.remove(task);
        scanTile(server, task);
    }

    private static void scanTile(MinecraftServer server, ScanTask task) {
        ServerPlayer player = server.getPlayerList().getPlayer(task.playerUuid());
        if (player == null) {
            return;
        }
        ServerLevel level = server.getLevel(task.dimension());
        if (level == null) {
            return;
        }
        MapBookState state = MapBookStateManager.INSTANCE.getServerState(server, task.bookId());
        if (state == null) {
            return;
        }
        MapTileEntry entry = MapBookTiles.getOrCreate(state, level, task.gridX(), task.gridZ());
        if (entry == null) {
            return;
        }

        MapItemSavedData mapData = entry.data();
        if (!mapData.locked) {
            renderScaleZeroTile(level, mapData);
        }
        MapBookSync.sendBookSync(player, task.bookId(), state);
        MapBookSync.sendTileUpdate(player, entry.id(), mapData);
    }

    private static void renderScaleZeroTile(ServerLevel level, MapItemSavedData mapData) {
        int minWorldX = mapData.centerX - MapGridMath.TILE_HALF;
        int minWorldZ = mapData.centerZ - MapGridMath.TILE_HALF;
        int minY = level.getMinY();
        boolean hasCeiling = level.dimensionType().hasCeiling();

        MapSlopeShading.HeightColumnCache heightCache = new MapSlopeShading.HeightColumnCache();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos belowPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();

        for (int px = 0; px < MapGridMath.TILE_SIZE; px++) {
            int worldX = minWorldX + px;
            double prevNorthHeight = Double.NaN;

            for (int pz = -1; pz < MapGridMath.TILE_SIZE; pz++) {
                int worldZ = minWorldZ + pz;
                LevelChunk chunk = level.getChunk(worldX >> 4, worldZ >> 4);
                if (chunk.isEmpty()) {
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
                        MapColor.Brightness detected = MapColorEnhancer.brightnessOverride(surfaceState);
                        if (detected != null) {
                            forcedBrightness = detected;
                        }
                    } while (MapColorEnhancer.resolveScanMapColor(surfaceState, surfaceState.getMapColor(level, pos))
                            == MapColor.NONE && columnY > minY);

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

                Holder<Biome> biome = MapColorEnhancer.needsBiome(surfaceState) ? level.getBiome(pos) : null;
                int darkenSteps = MapColorEnhancer.darkenSteps(surfaceState, biome);
                MapColor color = MapColorEnhancer.resolveColor(surfaceState, biome, surfaceState.getMapColor(level, pos));

                double currentHeight = columnY;
                MapColor.Brightness baseBrightness;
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
                prevNorthHeight = currentHeight;

                if (pz >= 0) {
                    MapColor.Brightness finalBrightness = MapColorEnhancer.resolveBrightness(baseBrightness, forcedBrightness, darkenSteps);
                    mapData.updateColor(px, pz, color.getPackedId(finalBrightness));
                }
            }
        }
    }

    private static BlockState resolveFluidSurfaceState(Level level, BlockState state, BlockPos pos) {
        FluidState fluidState = state.getFluidState();
        if (!fluidState.isEmpty() && !state.isFaceSturdy(level, pos, Direction.UP)) {
            return fluidState.createLegacyBlock();
        }
        return state;
    }

    private record ScanTask(UUID playerUuid, ResourceKey<Level> dimension, int bookId, int gridX, int gridZ) {
    }
}
