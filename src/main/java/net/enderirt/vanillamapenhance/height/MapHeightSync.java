package net.enderirt.vanillamapenhance.height;

import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.enderirt.vanillamapenhance.mapbook.MapBookState;
import net.enderirt.vanillamapenhance.mapbook.MapBookStateManager;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Answers client {@link MapBookNetwork.HeightRequestPayload}s with the height tiles whose revision
 * changed. Only tiles of a map book the player is carrying are served, so heights never reveal
 * terrain the player has no map of.
 */
public final class MapHeightSync {
    /** Tiles sent per request at most; the client asks again for the rest on its next request. */
    private static final int MAX_TILES_PER_RESPONSE = 24;

    private MapHeightSync() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(MapBookNetwork.HeightRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();
            server.execute(() -> handleRequest(server, player, payload));
        });
    }

    private static void handleRequest(MinecraftServer server, ServerPlayer player, MapBookNetwork.HeightRequestPayload payload) {
        if (!isCarryingBook(player, payload.bookId())) {
            return;
        }
        MapBookState state = MapBookStateManager.INSTANCE.getServerState(server, payload.bookId());
        if (state == null) {
            return;
        }
        ServerLevel level = player.level();
        if (level.dimensionType().hasCeiling()) {
            return;
        }
        int sent = 0;
        for (MapBookNetwork.HeightRequest request : payload.tiles()) {
            if (sent >= MAX_TILES_PER_RESPONSE) {
                break;
            }
            if (state.findServerTileId(level, request.gridX(), request.gridZ()) == null) {
                continue;
            }
            MapHeightTile tile = MapHeightTile.get(server, level.dimension(), request.gridX(), request.gridZ());
            // Revision 0 means the tile was never written
            if (tile == null || tile.revision() == 0 || tile.revision() == request.knownRevision()) {
                continue;
            }
            ServerPlayNetworking.send(player, new MapBookNetwork.HeightTilePayload(
                    level.dimension(),
                    request.gridX(),
                    request.gridZ(),
                    tile.revision(),
                    MapHeightCodec.compress(tile.heightsView())
            ));
            sent++;
        }
    }

    private static boolean isCarryingBook(ServerPlayer player, int bookId) {
        if (bookId < 0) {
            return false;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() instanceof MapBookItem && MapBookItem.getBookId(stack) == bookId) {
                return true;
            }
        }
        return false;
    }
}
