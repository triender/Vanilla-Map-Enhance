package net.enderirt.vanillamapenhance.mapbook;

import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.List;

/** Server-to-client synchronization of map book tile lists and tile pixels. */
public final class MapBookSync {
    private MapBookSync() {
    }

    /** Sends the pending pixel/decoration changes of one tile to {@code player}. */
    public static void sendTileUpdate(ServerPlayer player, MapId id, MapItemSavedData data) {
        data.getHoldingPlayer(player);
        Packet<?> packet = data.getUpdatePacket(id, player);
        if (packet != null) {
            player.connection.send(packet);
        }
    }

    /** Sends the book's tile IDs together with their centers (client map data has no centers). */
    public static void sendBookSync(ServerPlayer player, int bookId, MapBookState state) {
        if (bookId < 0) {
            return;
        }
        ServerLevel level = player.level();
        List<MapBookNetwork.SyncedTile> syncedTiles = new ArrayList<>(state.size());
        for (int rawId : state.getMapIdsView()) {
            MapItemSavedData data = level.getMapData(new MapId(rawId));
            if (data != null) {
                syncedTiles.add(new MapBookNetwork.SyncedTile(rawId, data.centerX, data.centerZ));
            }
        }
        ServerPlayNetworking.send(player, new MapBookNetwork.MapBookSyncPayload(bookId, syncedTiles));
    }
}
