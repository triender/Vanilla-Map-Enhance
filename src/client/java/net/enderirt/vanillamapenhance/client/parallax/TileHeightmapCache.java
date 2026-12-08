package net.enderirt.vanillamapenhance.client.parallax;

import net.enderirt.vanillamapenhance.height.MapHeightCodec;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Client-side surface Y heights per scale-0 ({@code 128 x 128}) map tile, from two sources:
 * <ol>
 *   <li>Tiles sent by the server ({@code HeightTilePayload}), recorded while the map was drawn and
 *       therefore matching the map colors. These win.</li>
 *   <li>{@link Heightmap.Types#WORLD_SURFACE} of loaded client chunks around the player, a fallback
 *       for servers without the mod. It only fills pixels the server data leaves unknown.</li>
 * </ol>
 */
public final class TileHeightmapCache {
    public static final TileHeightmapCache INSTANCE = new TileHeightmapCache();

    public static final class TileHeightData {
        public final short[] heights = new short[MapGridMath.TILE_SIZE * MapGridMath.TILE_SIZE];
        /** Local change counter, used to re-upload GPU textures. */
        private int revision;
        /** Revision of the server data applied to this tile, or {@code -1} if none was received. */
        private int serverRevision = -1;

        private TileHeightData() {
            Arrays.fill(this.heights, MapHeightCodec.UNKNOWN);
        }

        public int revision() {
            return this.revision;
        }

        public int serverRevision() {
            return this.serverRevision;
        }
    }

    private final Map<ResourceKey<Level>, Map<Long, TileHeightData>> dimensions = new HashMap<>();

    private TileHeightmapCache() {
    }

    public @Nullable TileHeightData getTileByCenter(ResourceKey<Level> dimension, int centerX, int centerZ) {
        return getTileByGrid(dimension, MapGridMath.toGridCoord(centerX), MapGridMath.toGridCoord(centerZ));
    }

    public @Nullable TileHeightData getTileByGrid(ResourceKey<Level> dimension, int gridX, int gridZ) {
        Map<Long, TileHeightData> tiles = this.dimensions.get(dimension);
        return tiles != null ? tiles.get(MapGridMath.packGridKey(gridX, gridZ)) : null;
    }

    /** Server revision known for a tile, or {@code -1}. */
    public int getServerRevision(ResourceKey<Level> dimension, int gridX, int gridZ) {
        TileHeightData tile = getTileByGrid(dimension, gridX, gridZ);
        return tile != null ? tile.serverRevision : -1;
    }

    /**
     * Returns the cached surface Y height at world coordinates {@code (worldX, worldZ)},
     * or {@link MapHeightCodec#UNKNOWN} if unknown.
     */
    public short getHeightAt(ResourceKey<Level> dimension, int worldX, int worldZ) {
        int gridX = MapGridMath.toGridCoord(worldX);
        int gridZ = MapGridMath.toGridCoord(worldZ);
        TileHeightData tile = getTileByGrid(dimension, gridX, gridZ);
        if (tile == null) {
            return MapHeightCodec.UNKNOWN;
        }
        int localX = worldX - (MapGridMath.gridToCenter(gridX) - MapGridMath.TILE_HALF);
        int localZ = worldZ - (MapGridMath.gridToCenter(gridZ) - MapGridMath.TILE_HALF);
        if (localX < 0 || localX >= MapGridMath.TILE_SIZE || localZ < 0 || localZ >= MapGridMath.TILE_SIZE) {
            return MapHeightCodec.UNKNOWN;
        }
        return tile.heights[localZ * MapGridMath.TILE_SIZE + localX];
    }

    /**
     * Combined revision hash of a tile and its 8 immediate neighbors, used to detect border-halo updates.
     */
    public int getNeighborhoodRevision(ResourceKey<Level> dimension, int centerX, int centerZ) {
        Map<Long, TileHeightData> tiles = this.dimensions.get(dimension);
        if (tiles == null) {
            return 0;
        }
        int gx = MapGridMath.toGridCoord(centerX);
        int gz = MapGridMath.toGridCoord(centerZ);
        int hash = 1;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                TileHeightData tile = tiles.get(MapGridMath.packGridKey(gx + dx, gz + dz));
                hash = 31 * hash + (tile != null ? tile.revision : 0);
            }
        }
        return hash;
    }

    /** Replaces a tile with server-recorded heights; pixels the server never scanned keep local values. */
    public void applyServerTile(ResourceKey<Level> dimension, int gridX, int gridZ, int serverRevision, short[] heights) {
        Map<Long, TileHeightData> tiles = this.dimensions.computeIfAbsent(dimension, ignored -> new HashMap<>());
        TileHeightData tile = tiles.computeIfAbsent(MapGridMath.packGridKey(gridX, gridZ), ignored -> new TileHeightData());
        for (int i = 0; i < heights.length && i < tile.heights.length; i++) {
            if (heights[i] != MapHeightCodec.UNKNOWN) {
                tile.heights[i] = heights[i];
            }
        }
        tile.serverRevision = serverRevision;
        tile.revision++;
    }

    public void captureAroundPlayer(ClientLevel level, int centerChunkX, int centerChunkZ, int chunkRadius) {
        if (level.dimensionType().hasCeiling()) {
            return;
        }
        Map<Long, TileHeightData> tiles = this.dimensions.computeIfAbsent(level.dimension(), ignored -> new HashMap<>());
        int minBuildY = level.getMinY();

        for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
            for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                captureChunk(tiles, chunk, cx, cz, minBuildY);
            }
        }
    }

    private static void captureChunk(
            Map<Long, TileHeightData> tiles,
            LevelChunk chunk,
            int chunkX,
            int chunkZ,
            int minBuildY
    ) {
        int worldX0 = chunkX << 4;
        int worldZ0 = chunkZ << 4;
        int gridX = MapGridMath.toGridCoord(worldX0);
        int gridZ = MapGridMath.toGridCoord(worldZ0);
        long key = MapGridMath.packGridKey(gridX, gridZ);

        TileHeightData tile = tiles.computeIfAbsent(key, ignored -> new TileHeightData());
        // Server heights match the map colors; live terrain only fills the gaps they leave
        boolean fillOnly = tile.serverRevision >= 0;
        int tileOriginX = MapGridMath.gridToCenter(gridX) - MapGridMath.TILE_HALF;
        int tileOriginZ = MapGridMath.gridToCenter(gridZ) - MapGridMath.TILE_HALF;
        int localStartX = worldX0 - tileOriginX;
        int localStartZ = worldZ0 - tileOriginZ;

        boolean changed = false;
        for (int dz = 0; dz < 16; dz++) {
            int rowOffset = (localStartZ + dz) * MapGridMath.TILE_SIZE + localStartX;
            for (int dx = 0; dx < 16; dx++) {
                int rawHeight = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, dx, dz);
                if (rawHeight <= minBuildY) {
                    continue;
                }
                int index = rowOffset + dx;
                if (fillOnly && tile.heights[index] != MapHeightCodec.UNKNOWN) {
                    continue;
                }
                short clamped = (short) Math.clamp(rawHeight, Short.MIN_VALUE + 1, Short.MAX_VALUE);
                if (tile.heights[index] != clamped) {
                    tile.heights[index] = clamped;
                    changed = true;
                }
            }
        }
        if (changed) {
            tile.revision++;
        }
    }

    public void clear() {
        this.dimensions.clear();
    }
}
