package net.enderirt.vanillamapenhance.debug;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

/**
 * Debug command for rescanning the map book tiles around the player
 * (color config reloading is {@code /vme reload} in the main mod).
 */
public final class DebugCommands {
    private DebugCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("vme_debug")
                        .requires(DebugCommands::hasDebugAccess)
                        .then(Commands.literal("rescan")
                                .executes(ctx -> rescanTiles(ctx, 1))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(0, 3))
                                        .executes(ctx -> rescanTiles(ctx, IntegerArgumentType.getInteger(ctx, "radius")))
                                )
                        )
                )
        );
    }

    private static boolean hasDebugAccess(CommandSourceStack source) {
        if (source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            return true;
        }
        return source.getEntity() instanceof ServerPlayer player && player.isCreative();
    }

    private static int rescanTiles(CommandContext<CommandSourceStack> context, int radius) {
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            context.getSource().sendFailure(Component.literal("[VME Debug] Player required."));
            return 0;
        }
        ItemStack held = findHeldMapBook(player);
        if (held.isEmpty()) {
            context.getSource().sendFailure(Component.literal("[VME Debug] Hold a Map Book or Master Book first."));
            return 0;
        }

        MapBookItem.getOrCreateBookState(held, player.level().getServer());
        int bookId = MapBookItem.getBookId(held);
        int centerGridX = MapGridMath.toGridCoord(player.getBlockX());
        int centerGridZ = MapGridMath.toGridCoord(player.getBlockZ());
        int queued = 0;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                MasterTileScanner.enqueue(player, bookId, centerGridX + dx, centerGridZ + dz);
                queued++;
            }
        }

        int finalQueued = queued;
        context.getSource().sendSuccess(
                () -> Component.literal("[VME Debug] Queued " + finalQueued + " tile(s) for rescan.")
                        .withStyle(ChatFormatting.AQUA),
                false
        );
        return queued;
    }

    private static ItemStack findHeldMapBook(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof MapBookItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof MapBookItem) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }
}
