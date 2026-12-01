package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;

/**
 * Debug Master Map Book that opens {@code MasterMapBookScreen} with Ctrl+Left-Click teleport
 * and Ctrl+Right-Click paint-to-load tile scanning.
 */
public class MasterMapBookItem extends DebugMapBookItem {
    public MasterMapBookItem(
            Properties properties,
            MapRenderMode renderMode,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        super(properties, renderMode, emptyNameKey, modeTooltipKey, modeColor);
    }

    @Override
    protected void openBookScreen(ServerPlayer serverPlayer, int bookId) {
        ServerPlayNetworking.send(serverPlayer, new DebugNetwork.MasterBookOpenPayload(bookId));
    }
}
