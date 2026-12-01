package net.enderirt.vanillamapenhance.mapbook;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Lookup and creation of the scale-0 tiles stored in a {@link MapBookState}, on both sides.
 *
 * <p>On the client, vanilla map data carries no center coordinates, so every lookup also applies
 * the centers received through {@code MapBookSyncPayload}.
 */
public final class MapBookTiles {
    private MapBookTiles() {
    }

    /** A map belongs to a book view when it is a max-detail map of {@code level}'s dimension. */
    public static boolean isBookTile(@Nullable MapItemSavedData data, Level level) {
        return data != null
                && data.scale == MapGridMath.MAX_DETAIL_SCALE
                && data.dimension.equals(level.dimension());
    }

    public static void applyCenter(MapItemSavedData data, int centerX, int centerZ) {
        if (data.centerX != centerX || data.centerZ != centerZ) {
            ((MapStateAccessor) data).vme$setCenter(centerX, centerZ);
        }
    }

    /** Resolves one raw map ID of the book, or {@code null} if it is not a tile of {@code level}. */
    public static @Nullable MapTileEntry resolve(MapBookState state, Level level, int rawId) {
        MapId mapId = new MapId(rawId);
        MapItemSavedData data = level.getMapData(mapId);
        if (!isBookTile(data, level)) {
            return null;
        }
        if (level.isClientSide()) {
            MapBookState.TileCenter center = state.getClientCenter(rawId);
            if (center != null) {
                applyCenter(data, center.centerX(), center.centerZ());
            }
        }
        return new MapTileEntry(mapId, data);
    }

    /** All tiles of the book in {@code level}'s dimension. */
    public static List<MapTileEntry> inDimension(@Nullable MapBookState state, Level level) {
        List<MapTileEntry> tiles = new ArrayList<>();
        if (state == null) {
            return tiles;
        }
        for (int rawId : state.getMapIdsView()) {
            MapTileEntry entry = resolve(state, level, rawId);
            if (entry != null) {
                tiles.add(entry);
            }
        }
        return tiles;
    }

    public static @Nullable MapTileEntry find(MapBookState state, Level level, int gridX, int gridZ) {
        if (level instanceof ServerLevel serverLevel) {
            MapId mapId = state.findServerTileId(serverLevel, gridX, gridZ);
            if (mapId == null) {
                return null;
            }
            MapItemSavedData data = serverLevel.getMapData(mapId);
            return data != null ? new MapTileEntry(mapId, data) : null;
        }
        for (int rawId : state.getClientTileIdsAtGrid(gridX, gridZ)) {
            MapTileEntry entry = resolve(state, level, rawId);
            if (entry != null) {
                return entry;
            }
        }
        return null;
    }

    /** Tile under {@code pos}, or the closest tile of the dimension when the player is outside explored tiles. */
    public static @Nullable MapTileEntry nearest(@Nullable MapBookState state, Level level, Vec3 pos) {
        if (state == null || state.size() == 0) {
            return null;
        }
        int gridX = MapGridMath.toGridCoord((int) Math.floor(pos.x));
        int gridZ = MapGridMath.toGridCoord((int) Math.floor(pos.z));
        MapTileEntry direct = find(state, level, gridX, gridZ);
        if (direct != null) {
            return direct;
        }

        MapTileEntry nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (int rawId : state.getMapIdsView()) {
            MapTileEntry entry = resolve(state, level, rawId);
            if (entry == null) {
                continue;
            }
            double dist = MapGridMath.distanceToTileEdge(entry.data().centerX, entry.data().centerZ, pos.x, pos.z);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = entry;
            }
        }
        return nearest;
    }

    public static @Nullable MapTileEntry getOrCreate(MapBookState state, ServerLevel level, int gridX, int gridZ) {
        MapTileEntry existing = find(state, level, gridX, gridZ);
        return existing != null ? existing : create(state, level, gridX, gridZ);
    }

    public static @Nullable MapTileEntry create(MapBookState state, ServerLevel level, int gridX, int gridZ) {
        ItemStack createdMap = MapItem.create(
                level,
                MapGridMath.gridToCenter(gridX),
                MapGridMath.gridToCenter(gridZ),
                MapGridMath.MAX_DETAIL_SCALE,
                true,
                false
        );
        MapId createdId = createdMap.get(DataComponents.MAP_ID);
        if (createdId == null) {
            return null;
        }
        MapItemSavedData createdData = level.getMapData(createdId);
        if (createdData == null) {
            return null;
        }
        state.addMapId(createdId.id());
        return new MapTileEntry(createdId, createdData);
    }
}
