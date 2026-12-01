package net.enderirt.vanillamapenhance.mapbook;

import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages server-side persistent {@link MapBookState} storage and client-side synchronized cache.
 *
 * <p>Adapted from {@code MapBookStateManager} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
public final class MapBookStateManager {
    public static final MapBookStateManager INSTANCE = new MapBookStateManager();

    private final Map<Integer, MapBookState> clientStates = new ConcurrentHashMap<>();

    private MapBookStateManager() {
    }

    public @Nullable MapBookState getServerState(MinecraftServer server, int bookId) {
        if (bookId < 0) {
            return null;
        }
        return server.getDataStorage().get(MapBookState.createType(stateId(bookId)));
    }

    private void putServerState(MinecraftServer server, int bookId, MapBookState state) {
        server.getDataStorage().set(MapBookState.createType(stateId(bookId)), state);
    }

    public record AllocatedBook(int bookId, MapBookState state) {
    }

    public AllocatedBook createServerState(MinecraftServer server) {
        MapBookIdCountsState counts = server.getDataStorage().computeIfAbsent(MapBookIdCountsState.TYPE);
        int id = counts.allocateNextId();
        MapBookState state = new MapBookState();
        state.setDirty();
        putServerState(server, id, state);
        return new AllocatedBook(id, state);
    }

    public @Nullable MapBookState getClientState(int bookId) {
        if (bookId < 0) {
            return null;
        }
        return clientStates.get(bookId);
    }

    public void putClientState(int bookId, List<MapBookNetwork.SyncedTile> tiles) {
        if (bookId < 0) {
            return;
        }
        clientStates.put(bookId, MapBookState.fromSyncedTiles(tiles));
    }

    public void clearClientCache() {
        clientStates.clear();
    }

    private static Identifier stateId(int bookId) {
        return VanillaMapEnhanceMod.id("map_book/" + bookId);
    }
}
