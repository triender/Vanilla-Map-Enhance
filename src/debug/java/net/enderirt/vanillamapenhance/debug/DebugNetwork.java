package net.enderirt.vanillamapenhance.debug;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.NonNull;

/**
 * Debug-only networking payloads for Master Map Book screen opening, teleporting, and tile scanning.
 */
public final class DebugNetwork {
    private DebugNetwork() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DebugItems.DEBUG_NAMESPACE, path);
    }

    public record MasterBookOpenPayload(int bookId) implements CustomPacketPayload {
        public static final Type<MasterBookOpenPayload> TYPE = new Type<>(id("master_book_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MasterBookOpenPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MasterBookOpenPayload::bookId,
                MasterBookOpenPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MasterTeleportPayload(int worldX, int worldZ) implements CustomPacketPayload {
        public static final Type<MasterTeleportPayload> TYPE = new Type<>(id("master_teleport"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MasterTeleportPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MasterTeleportPayload::worldX,
                ByteBufCodecs.VAR_INT,
                MasterTeleportPayload::worldZ,
                MasterTeleportPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MasterScanTilePayload(int bookId, int gridX, int gridZ) implements CustomPacketPayload {
        public static final Type<MasterScanTilePayload> TYPE = new Type<>(id("master_scan_tile"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MasterScanTilePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MasterScanTilePayload::bookId,
                ByteBufCodecs.VAR_INT,
                MasterScanTilePayload::gridX,
                ByteBufCodecs.VAR_INT,
                MasterScanTilePayload::gridZ,
                MasterScanTilePayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(MasterBookOpenPayload.TYPE, MasterBookOpenPayload.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MasterTeleportPayload.TYPE, MasterTeleportPayload.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MasterScanTilePayload.TYPE, MasterScanTilePayload.STREAM_CODEC);

        ServerPlayNetworking.registerGlobalReceiver(MasterTeleportPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!hasMasterAccess(player)) {
                return;
            }
            ServerLevel level = player.level();
            int x = payload.worldX();
            int z = payload.worldZ();
            level.getChunk(x >> 4, z >> 4);
            int y = Math.max(level.getMinY() + 1, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
            player.teleportTo(x + 0.5, y + 1.0, z + 0.5);
        });

        ServerPlayNetworking.registerGlobalReceiver(MasterScanTilePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!hasMasterAccess(player)) {
                return;
            }
            MasterTileScanner.enqueue(player, payload.bookId(), payload.gridX(), payload.gridZ());
        });
    }

    private static boolean hasMasterAccess(ServerPlayer player) {
        return player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }
}
