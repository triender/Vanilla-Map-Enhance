package net.enderirt.vanillamapenhance;

import net.enderirt.vanillamapenhance.client.mapbook.MapBookScreen;
import net.enderirt.vanillamapenhance.client.parallax.HeightSyncClient;
import net.enderirt.vanillamapenhance.client.parallax.MapClientSettings;
import net.enderirt.vanillamapenhance.client.parallax.ParallaxPipelines;
import net.enderirt.vanillamapenhance.client.parallax.TileHeightmapCache;
import net.enderirt.vanillamapenhance.debug.client.DebugClientBootstrap;
import net.enderirt.vanillamapenhance.mapbook.MapBookStateManager;
import net.enderirt.vanillamapenhance.mapbook.MapBookTiles;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ServiceLoader;

public class VanillaMapEnhanceClient implements ClientModInitializer {
    private int heightCaptureTick;

    @Override
    public void onInitializeClient() {
        MapClientSettings.INSTANCE.load();
        ParallaxPipelines.init();
        HeightSyncClient.register();

        ClientPlayNetworking.registerGlobalReceiver(MapBookNetwork.RenderModeSyncPayload.TYPE, (payload, context) ->
                context.client().execute(() ->
                        MapClientSettings.INSTANCE.updateServerRenderMode(payload.enhanced(), payload.canEdit())
                )
        );

        ClientPlayNetworking.registerGlobalReceiver(MapBookNetwork.MapBookSyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    MapBookStateManager.INSTANCE.putClientState(payload.bookId(), payload.tiles());
                    if (context.client().level == null) {
                        return;
                    }
                    for (MapBookNetwork.SyncedTile tile : payload.tiles()) {
                        MapItemSavedData mapData = context.client().level.getMapData(new MapId(tile.mapId()));
                        if (mapData != null) {
                            MapBookTiles.applyCenter(mapData, tile.centerX(), tile.centerZ());
                        }
                    }
                })
        );

        ClientPlayNetworking.registerGlobalReceiver(MapBookNetwork.MapBookOpenPayload.TYPE, (payload, context) ->
                context.client().execute(() ->
                        context.client().gui.setScreen(new MapBookScreen(payload.bookId()))
                )
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) {
                return;
            }
            if ((this.heightCaptureTick++ % 10) == 0) {
                int chunkRadius = Math.min(10, client.options.renderDistance().get());
                TileHeightmapCache.INSTANCE.captureAroundPlayer(
                        client.level,
                        SectionPos.blockToSectionCoord(client.player.getBlockX()),
                        SectionPos.blockToSectionCoord(client.player.getBlockZ()),
                        chunkRadius
                );
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MapBookStateManager.INSTANCE.clearClientCache();
            TileHeightmapCache.INSTANCE.clear();
            MapClientSettings.INSTANCE.resetServerState();
        });

        ServiceLoader.load(DebugClientBootstrap.class).forEach(DebugClientBootstrap::onInitializeClient);
    }
}
