package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.enderirt.vanillamapenhance.mapbook.MapBookState;
import net.enderirt.vanillamapenhance.mapbook.MapBookStateManager;
import net.enderirt.vanillamapenhance.mapbook.MapBookSync;
import net.enderirt.vanillamapenhance.mapbook.MapBookTiles;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.enderirt.vanillamapenhance.mapbook.MapTileRepainter;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * Throttled server-side tile scanner (1 tile per tick) used by the Master Map Book
 * paint-to-load feature and {@code /vme_debug rescan}.
 *
 * <p>Automatically synchronizes every carried {@link MapBookItem} in the player's inventory
 * (Map Book, Vanilla Map Book, Master Map Book), rendering each tile with that book's own
 * {@link MapRenderMode} via {@link MapTileRepainter#renderScaleZeroTile}.
 */
public final class MasterTileScanner {
    private static final Queue<ScanTask> QUEUE = new ArrayDeque<>();
    private static final Set<ScanTask> PENDING = new HashSet<>();

    private MasterTileScanner() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(MasterTileScanner::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            QUEUE.clear();
            PENDING.clear();
        });
    }

    public static void enqueue(ServerPlayer player, int primaryBookId, int gridX, int gridZ) {
        MinecraftServer server = player.level().getServer();
        ResourceKey<Level> dimension = player.level().dimension();
        UUID playerUuid = player.getUUID();
        Set<Integer> queuedBookIds = new HashSet<>();

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!(stack.getItem() instanceof MapBookItem bookItem)) {
                continue;
            }
            MapBookItem.getOrCreateBookState(stack, server);
            int carriedBookId = MapBookItem.getBookId(stack);
            if (carriedBookId >= 0 && queuedBookIds.add(carriedBookId)) {
                enqueueTask(new ScanTask(playerUuid, dimension, carriedBookId, bookItem.getRenderMode(), gridX, gridZ));
            }
        }

        if (primaryBookId >= 0 && queuedBookIds.add(primaryBookId)) {
            enqueueTask(new ScanTask(playerUuid, dimension, primaryBookId, MapRenderMode.getDefaultMode(), gridX, gridZ));
        }
    }

    private static void enqueueTask(ScanTask task) {
        if (PENDING.add(task)) {
            QUEUE.add(task);
        }
    }

    private static void tick(MinecraftServer server) {
        ScanTask task = QUEUE.poll();
        if (task == null) {
            return;
        }
        PENDING.remove(task);
        scanTile(server, task);
    }

    private static void scanTile(MinecraftServer server, ScanTask task) {
        ServerPlayer player = server.getPlayerList().getPlayer(task.playerUuid());
        if (player == null) {
            return;
        }
        ServerLevel level = server.getLevel(task.dimension());
        if (level == null) {
            return;
        }
        MapBookState state = MapBookStateManager.INSTANCE.getServerState(server, task.bookId());
        if (state == null) {
            return;
        }
        MapTileEntry entry = MapBookTiles.getOrCreate(state, level, task.gridX(), task.gridZ());
        if (entry == null) {
            return;
        }

        MapItemSavedData mapData = entry.data();
        if (!mapData.locked) {
            MapTileRepainter.renderScaleZeroTile(level, mapData, task.renderMode(), false);
        }
        MapBookSync.sendBookSync(player, task.bookId(), state);
        MapBookSync.sendTileUpdate(player, entry.id(), mapData);
    }

    private record ScanTask(
            UUID playerUuid,
            ResourceKey<Level> dimension,
            int bookId,
            MapRenderMode renderMode,
            int gridX,
            int gridZ
    ) {
    }
}
