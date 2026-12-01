package net.enderirt.vanillamapenhance.mapbook;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persistent list of scale-0 vanilla {@code MapId}s belonging to a simplified map book,
 * backed by a lazily built per-dimension grid index for O(1) server-side tile lookups.
 *
 * <p>SavedData structure adapted from {@code MapBookState} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
public class MapBookState extends SavedData {
    public static final Codec<MapBookState> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.INT.listOf().optionalFieldOf("map_ids", List.of())
                            .forGetter(state -> List.copyOf(state.mapIds))
            ).apply(instance, MapBookState::new)
    );

    public record TileCenter(int centerX, int centerZ) {
    }

    private final Set<Integer> mapIds = new LinkedHashSet<>();
    private final Set<Integer> unmodifiableMapIds = Collections.unmodifiableSet(this.mapIds);
    private final Map<Integer, TileCenter> clientCenters = new HashMap<>();
    private final Map<Long, List<Integer>> clientGridIndex = new HashMap<>();
    private final Map<ResourceKey<Level>, Map<Long, MapId>> serverGridIndex = new HashMap<>();
    private long lastUpdatedGameTime = Long.MIN_VALUE;

    public MapBookState() {
    }

    public MapBookState(List<Integer> ids) {
        this.mapIds.addAll(ids);
    }

    public static MapBookState fromSyncedTiles(List<MapBookNetwork.SyncedTile> tiles) {
        MapBookState state = new MapBookState();
        for (MapBookNetwork.SyncedTile tile : tiles) {
            state.mapIds.add(tile.mapId());
            state.clientCenters.put(tile.mapId(), new TileCenter(tile.centerX(), tile.centerZ()));
            long gridKey = MapGridMath.packGridKey(
                    MapGridMath.toGridCoord(tile.centerX()),
                    MapGridMath.toGridCoord(tile.centerZ())
            );
            state.clientGridIndex.computeIfAbsent(gridKey, ignored -> new ArrayList<>(1)).add(tile.mapId());
        }
        return state;
    }

    public @Nullable TileCenter getClientCenter(int mapId) {
        return this.clientCenters.get(mapId);
    }

    public List<Integer> getClientTileIdsAtGrid(int gridX, int gridZ) {
        return this.clientGridIndex.getOrDefault(MapGridMath.packGridKey(gridX, gridZ), List.of());
    }

    public static SavedDataType<MapBookState> createType(Identifier id) {
        return new SavedDataType<>(id, MapBookState::new, CODEC, DataFixTypes.SAVED_DATA_MAP_DATA);
    }

    public boolean addMapId(int mapId) {
        if (this.mapIds.add(mapId)) {
            this.serverGridIndex.clear();
            this.setDirty();
            return true;
        }
        return false;
    }

    public boolean removeMapId(int mapId) {
        if (this.mapIds.remove(mapId)) {
            this.serverGridIndex.clear();
            this.setDirty();
            return true;
        }
        return false;
    }

    public boolean containsMapId(int mapId) {
        return this.mapIds.contains(mapId);
    }

    /**
     * Returns a zero-allocation unmodifiable view of the stored raw map IDs.
     */
    public Set<Integer> getMapIdsView() {
        return this.unmodifiableMapIds;
    }

    /**
     * Returns an immutable snapshot, safe to iterate while adding or removing IDs.
     */
    public List<Integer> getMapIds() {
        return List.copyOf(this.mapIds);
    }

    /**
     * Looks up the scale-0 {@link MapId} covering {@code (gridX, gridZ)} in {@code level}'s
     * dimension in amortized O(1) time.
     */
    public @Nullable MapId findServerTileId(ServerLevel level, int gridX, int gridZ) {
        Map<Long, MapId> index = this.serverGridIndex.computeIfAbsent(level.dimension(), dimension -> {
            Map<Long, MapId> byGrid = new HashMap<>();
            for (int rawId : this.mapIds) {
                MapId mapId = new MapId(rawId);
                MapItemSavedData data = level.getMapData(mapId);
                if (MapBookTiles.isBookTile(data, level)) {
                    long key = MapGridMath.packGridKey(
                            MapGridMath.toGridCoord(data.centerX),
                            MapGridMath.toGridCoord(data.centerZ)
                    );
                    byGrid.putIfAbsent(key, mapId);
                }
            }
            return byGrid;
        });
        return index.get(MapGridMath.packGridKey(gridX, gridZ));
    }

    public int size() {
        return this.mapIds.size();
    }

    /**
     * Prevents duplicate per-tick updates when a player carries multiple stacks sharing the same book ID.
     */
    public boolean tryMarkUpdatedAtTick(long gameTime) {
        if (this.lastUpdatedGameTime == gameTime) {
            return false;
        }
        this.lastUpdatedGameTime = gameTime;
        return true;
    }
}
