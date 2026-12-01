package net.enderirt.vanillamapenhance.debug.client;

import net.enderirt.vanillamapenhance.debug.DebugNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class DebugClientInit implements DebugClientBootstrap {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(DebugNetwork.MasterBookOpenPayload.TYPE, (payload, context) ->
                context.client().execute(() ->
                        context.client().gui.setScreen(new MasterMapBookScreen(payload.bookId()))
                )
        );
    }
}
