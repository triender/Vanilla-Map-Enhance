package net.enderirt.vanillamapenhance.mapbook;

import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.enderirt.vanillamapenhance.registry.ModDataComponents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Simplified continuous atlas item locked to maximum detail ({@code scale = 0}, {@code 128 x 128} tiles).
 *
 * <ul>
 *   <li>Automatically creates and updates scale-0 map tiles as the player explores with the book in the inventory.</li>
 *   <li>Accepts loose scale-0 {@code filled_map} items clicked onto it in inventory (bundle-style).</li>
 *   <li>Right-clicking a banner toggles its marker on the covering tile.</li>
 *   <li>Right-clicking in air opens the zoomable world map screen.</li>
 * </ul>
 *
 * <p>Core map book item concepts adapted from {@code MapBookItem} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
public class MapBookItem extends Item {
    /** Books that are carried but not held update every 4th tick. */
    private static final long BACKGROUND_UPDATE_INTERVAL_TICKS = 4L;
    /** Periodic full tile-list resync, in case the client missed a payload. */
    private static final long FULL_SYNC_INTERVAL_TICKS = 200L;

    public MapBookItem(Properties properties) {
        super(properties);
    }

    // ---------------------------------------------------------------- extension points (debug books)

    protected MapRenderMode getRenderMode() {
        return MapRenderMode.getDefaultMode();
    }

    protected void runMapUpdate(Runnable updateAction) {
        MapRenderMode.runWith(getRenderMode(), updateAction);
    }

    protected String getEmptyNameKey() {
        return "item.vanilla_map_enhance.map_book_empty";
    }

    protected void openBookScreen(ServerPlayer serverPlayer, int bookId) {
        ServerPlayNetworking.send(serverPlayer, new MapBookNetwork.MapBookOpenPayload(bookId));
    }

    // ---------------------------------------------------------------- book state

    public static int getBookId(ItemStack stack) {
        Integer id = stack.get(ModDataComponents.MAP_BOOK_ID);
        return id != null ? id : -1;
    }

    public static boolean hasBookId(ItemStack stack) {
        return getBookId(stack) >= 0;
    }

    public static @Nullable MapBookState getBookState(ItemStack stack, Level level) {
        int bookId = getBookId(stack);
        if (bookId < 0) {
            return null;
        }
        if (level.isClientSide()) {
            return MapBookStateManager.INSTANCE.getClientState(bookId);
        }
        MinecraftServer server = level.getServer();
        return server != null ? MapBookStateManager.INSTANCE.getServerState(server, bookId) : null;
    }

    public static MapBookState getOrCreateBookState(ItemStack stack, MinecraftServer server) {
        int bookId = getBookId(stack);
        if (bookId >= 0) {
            MapBookState existing = MapBookStateManager.INSTANCE.getServerState(server, bookId);
            if (existing != null) {
                return existing;
            }
        }
        MapBookStateManager.AllocatedBook allocated = MapBookStateManager.INSTANCE.createServerState(server);
        stack.set(ModDataComponents.MAP_BOOK_ID, allocated.bookId());
        return allocated.state();
    }

    // ---------------------------------------------------------------- interactions

    @Override
    public boolean overrideOtherStackedOnMe(
            @NonNull ItemStack bookStack,
            @NonNull ItemStack carriedStack,
            @NonNull Slot slot,
            @NonNull ClickAction clickAction,
            @NonNull Player player,
            @NonNull SlotAccess carriedAccess
    ) {
        if (clickAction != ClickAction.SECONDARY || !carriedStack.is(Items.FILLED_MAP)) {
            return false;
        }
        MapId mapId = carriedStack.get(DataComponents.MAP_ID);
        if (mapId == null) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        ServerLevel level = serverPlayer.level();
        MapItemSavedData mapData = level.getMapData(mapId);
        if (mapData == null || mapData.scale != MapGridMath.MAX_DETAIL_SCALE || mapData.locked) {
            return false;
        }
        MapBookState state = getOrCreateBookState(bookStack, level.getServer());
        if (state.containsMapId(mapId.id())) {
            return false;
        }
        // Replace any existing tile at the exact same (dimension, centerX, centerZ); iterate a snapshot while removing
        for (int existingRawId : state.getMapIds()) {
            MapItemSavedData existing = level.getMapData(new MapId(existingRawId));
            if (existing != null
                    && existing.dimension.equals(mapData.dimension)
                    && existing.centerX == mapData.centerX
                    && existing.centerZ == mapData.centerZ) {
                state.removeMapId(existingRawId);
            }
        }
        state.addMapId(mapId.id());
        if (!player.hasInfiniteMaterials()) {
            carriedStack.shrink(1);
        }
        MapBookSync.sendBookSync(serverPlayer, getBookId(bookStack), state);
        MapBookSync.sendTileUpdate(serverPlayer, mapId, mapData);
        level.playSound(null, player, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, player.getSoundSource(), 1.0f, 1.0f);
        return true;
    }

    @Override
    public @NonNull InteractionResult useOn(@NonNull UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        BlockState blockState = level.getBlockState(clickedPos);
        if (!blockState.is(BlockTags.BANNERS)) {
            return super.useOn(context);
        }
        if (level instanceof ServerLevel serverLevel) {
            ItemStack stack = context.getItemInHand();
            MapBookState state = getOrCreateBookState(stack, serverLevel.getServer());
            MapTileEntry tile = MapBookTiles.getOrCreate(
                    state,
                    serverLevel,
                    MapGridMath.toGridCoord(clickedPos.getX()),
                    MapGridMath.toGridCoord(clickedPos.getZ())
            );
            if (tile == null || !tile.data().toggleBanner(serverLevel, clickedPos)) {
                return InteractionResult.FAIL;
            }
            if (context.getPlayer() instanceof ServerPlayer serverPlayer) {
                MapBookSync.sendBookSync(serverPlayer, getBookId(stack), state);
                MapBookSync.sendTileUpdate(serverPlayer, tile.id(), tile.data());
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @NonNull InteractionResult use(@NonNull Level level, @NonNull Player player, @NonNull InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            ServerLevel serverLevel = serverPlayer.level();
            ItemStack stack = player.getItemInHand(hand);
            MapBookState state = getOrCreateBookState(stack, serverLevel.getServer());
            MapBookTiles.getOrCreate(
                    state,
                    serverLevel,
                    MapGridMath.toGridCoord(player.getBlockX()),
                    MapGridMath.toGridCoord(player.getBlockZ())
            );

            // Sync all tiles in the current dimension before opening the screen so client textures are fresh
            for (MapTileEntry entry : MapBookTiles.inDimension(state, serverLevel)) {
                MapBookSync.sendTileUpdate(serverPlayer, entry.id(), entry.data());
            }
            int bookId = getBookId(stack);
            MapBookSync.sendBookSync(serverPlayer, bookId, state);

            if (bookId >= 0) {
                openBookScreen(serverPlayer, bookId);
                serverLevel.playSound(null, player, SoundEvents.BOOK_PAGE_TURN, player.getSoundSource(), 1.0f, 1.0f);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(
            @NonNull ItemStack stack,
            @NonNull ServerLevel level,
            @NonNull Entity entity,
            @Nullable EquipmentSlot slot
    ) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        long gameTime = level.getGameTime();
        boolean held = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND || player.getOffhandItem() == stack;
        if (!held && gameTime % BACKGROUND_UPDATE_INTERVAL_TICKS != 0L) {
            return;
        }
        MapBookState state = getOrCreateBookState(stack, level.getServer());
        if (!state.tryMarkUpdatedAtTick(gameTime)) {
            return;
        }

        // Create and update tiles the vanilla update radius reaches, in the 3x3 grid around the player
        Vec3 pos = player.position();
        int playerGridX = MapGridMath.toGridCoord(player.getBlockX());
        int playerGridZ = MapGridMath.toGridCoord(player.getBlockZ());
        boolean createdNew = false;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int gx = playerGridX + dx;
                int gz = playerGridZ + dz;
                MapTileEntry entry = MapBookTiles.find(state, level, gx, gz);
                if (entry == null && MapGridMath.shouldAutoCreateTile(gx, gz, pos.x, pos.z)) {
                    entry = MapBookTiles.create(state, level, gx, gz);
                    createdNew |= entry != null;
                }
                if (entry == null) {
                    continue;
                }
                MapItemSavedData data = entry.data();
                if (MapGridMath.distanceToTileEdge(data.centerX, data.centerZ, pos.x, pos.z) < MapGridMath.TILE_SIZE) {
                    data.tickCarriedBy(player, stack, null);
                    if (!data.locked) {
                        runMapUpdate(() -> ((MapItem) Items.FILLED_MAP).update(level, player, data));
                    }
                    MapBookSync.sendTileUpdate(player, entry.id(), data);
                }
            }
        }

        if (createdNew || gameTime % FULL_SYNC_INTERVAL_TICKS == 0L) {
            MapBookSync.sendBookSync(player, getBookId(stack), state);
        }
    }

    // ---------------------------------------------------------------- display

    @Override
    public @NonNull Component getName(@NonNull ItemStack stack) {
        if (!hasBookId(stack)) {
            return Component.translatable(getEmptyNameKey());
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(
            @NonNull ItemStack stack,
            Item.@NonNull TooltipContext context,
            @NonNull TooltipDisplay displayComponent,
            @NonNull Consumer<Component> textConsumer,
            @NonNull TooltipFlag flag
    ) {
        int bookId = getBookId(stack);
        if (bookId >= 0) {
            textConsumer.accept(Component.translatable("item.vanilla_map_enhance.map_book_id", bookId + 1)
                    .withStyle(ChatFormatting.GRAY));
            MapBookState clientState = MapBookStateManager.INSTANCE.getClientState(bookId);
            if (clientState != null) {
                textConsumer.accept(Component.translatable("item.vanilla_map_enhance.map_book_tiles", clientState.size())
                        .withStyle(ChatFormatting.GRAY));
            }
        } else {
            textConsumer.accept(Component.translatable("item.vanilla_map_enhance.map_book_hint")
                    .withStyle(ChatFormatting.GRAY));
        }
        textConsumer.accept(Component.translatable("item.vanilla_map_enhance.map_book_usage")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
