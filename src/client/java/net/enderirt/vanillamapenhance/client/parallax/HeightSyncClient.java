package net.enderirt.vanillamapenhance.client.parallax;

import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.height.MapHeightCodec;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side of the server height tiles: requests the tiles on screen and stores the replies in
 * {@link TileHeightmapCache}. On servers without the mod nothing is sent and the cache keeps using
 * live chunk heights.
 */
public final class HeightSyncClient {
    private HeightSyncClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MapBookNetwork.HeightTilePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    ClientLevel level = context.client().level;
                    if (level == null || !level.dimension().equals(payload.dimension())) {
                        return;
                    }
                    short[] heights = MapHeightCodec.decompress(payload.data());
                    if (heights == null) {
                        VanillaMapEnhanceMod.LOGGER.warn(
                                "Ignoring malformed height tile ({}, {})", payload.gridX(), payload.gridZ()
                        );
                        return;
                    }
                    TileHeightmapCache.INSTANCE.applyServerTile(
                            payload.dimension(),
                            payload.gridX(),
                            payload.gridZ(),
                            payload.revision(),
                            heights
                    );
                })
        );
    }

    /**
     * Asks the server for the heights of {@code tiles} (already sorted by priority), sending the
     * revision the client has so the server only replies for new or changed tiles.
     */
    public static void request(int bookId, ClientLevel level, List<MapTileEntry> tiles) {
        if (bookId < 0 || tiles.isEmpty() || !ClientPlayNetworking.canSend(MapBookNetwork.HeightRequestPayload.TYPE)) {
            return;
        }
        int count = Math.min(tiles.size(), MapBookNetwork.HeightRequestPayload.MAX_TILES);
        List<MapBookNetwork.HeightRequest> requests = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            MapTileEntry entry = tiles.get(i);
            int gridX = MapGridMath.toGridCoord(entry.data().centerX);
            int gridZ = MapGridMath.toGridCoord(entry.data().centerZ);
            requests.add(new MapBookNetwork.HeightRequest(
                    gridX,
                    gridZ,
                    TileHeightmapCache.INSTANCE.getServerRevision(level.dimension(), gridX, gridZ)
            ));
        }
        ClientPlayNetworking.send(new MapBookNetwork.HeightRequestPayload(bookId, requests));
    }
}
