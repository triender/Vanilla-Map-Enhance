package net.enderirt.vanillamapenhance.network;

import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * Play-phase payloads for map book state synchronization (bundled with tile center coordinates),
 * screen opening, render mode settings and per-tile surface heights for the 2.5D view.
 */
public final class MapBookNetwork {
    private MapBookNetwork() {
    }

    public record SyncedTile(int mapId, int centerX, int centerZ) {
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncedTile> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                SyncedTile::mapId,
                ByteBufCodecs.VAR_INT,
                SyncedTile::centerX,
                ByteBufCodecs.VAR_INT,
                SyncedTile::centerZ,
                SyncedTile::new
        );
    }

    public record MapBookSyncPayload(int bookId, List<SyncedTile> tiles) implements CustomPacketPayload {
        public static final Type<MapBookSyncPayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("map_book_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MapBookSyncPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MapBookSyncPayload::bookId,
                SyncedTile.STREAM_CODEC.apply(ByteBufCodecs.list()),
                MapBookSyncPayload::tiles,
                MapBookSyncPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MapBookOpenPayload(int bookId) implements CustomPacketPayload {
        public static final Type<MapBookOpenPayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("map_book_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MapBookOpenPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MapBookOpenPayload::bookId,
                MapBookOpenPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RenderModeSyncPayload(boolean enhanced, boolean canEdit) implements CustomPacketPayload {
        public static final Type<RenderModeSyncPayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("render_mode_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RenderModeSyncPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL,
                RenderModeSyncPayload::enhanced,
                ByteBufCodecs.BOOL,
                RenderModeSyncPayload::canEdit,
                RenderModeSyncPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetRenderModePayload(boolean enhanced) implements CustomPacketPayload {
        public static final Type<SetRenderModePayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("set_render_mode"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetRenderModePayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL,
                SetRenderModePayload::enhanced,
                SetRenderModePayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** One tile the client wants heights for, with the revision it already has ({@code -1} for none). */
    public record HeightRequest(int gridX, int gridZ, int knownRevision) {
        public static final StreamCodec<RegistryFriendlyByteBuf, HeightRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                HeightRequest::gridX,
                ByteBufCodecs.VAR_INT,
                HeightRequest::gridZ,
                ByteBufCodecs.VAR_INT,
                HeightRequest::knownRevision,
                HeightRequest::new
        );
    }

    /** Client asks for the heights of tiles of {@code bookId} in its current dimension. */
    public record HeightRequestPayload(int bookId, List<HeightRequest> tiles) implements CustomPacketPayload {
        public static final int MAX_TILES = 256;
        public static final Type<HeightRequestPayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("height_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HeightRequestPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                HeightRequestPayload::bookId,
                HeightRequest.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_TILES)),
                HeightRequestPayload::tiles,
                HeightRequestPayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Deflated, byte-planar surface heights of one tile (see {@code MapHeightCodec}). */
    public record HeightTilePayload(
            ResourceKey<Level> dimension,
            int gridX,
            int gridZ,
            int revision,
            byte[] data
    ) implements CustomPacketPayload {
        /** Upper bound of a compressed tile; the raw tile is 32 KiB and deflate never grows it much. */
        public static final int MAX_DATA_BYTES = 40_000;
        public static final Type<HeightTilePayload> TYPE = new Type<>(VanillaMapEnhanceMod.id("height_tile"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HeightTilePayload> STREAM_CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION),
                HeightTilePayload::dimension,
                ByteBufCodecs.VAR_INT,
                HeightTilePayload::gridX,
                ByteBufCodecs.VAR_INT,
                HeightTilePayload::gridZ,
                ByteBufCodecs.VAR_INT,
                HeightTilePayload::revision,
                ByteBufCodecs.byteArray(MAX_DATA_BYTES),
                HeightTilePayload::data,
                HeightTilePayload::new
        );

        @Override
        public @NonNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(MapBookSyncPayload.TYPE, MapBookSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(MapBookOpenPayload.TYPE, MapBookOpenPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RenderModeSyncPayload.TYPE, RenderModeSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HeightTilePayload.TYPE, HeightTilePayload.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SetRenderModePayload.TYPE, SetRenderModePayload.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(HeightRequestPayload.TYPE, HeightRequestPayload.STREAM_CODEC);
    }
}
