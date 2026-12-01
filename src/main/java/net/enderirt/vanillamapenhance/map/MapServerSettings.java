package net.enderirt.vanillamapenhance.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Persists server-side map settings ({@code config/vanilla_map_enhance/settings.json}) such as the
 * active {@link MapRenderMode} ({@code enhanced} vs {@code vanilla}) and synchronizes them to clients.
 */
public final class MapServerSettings {
    private static final String FILE_NAME = "settings.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private MapServerSettings() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> load());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                syncToPlayer(server, handler.player)
        );

        ServerPlayNetworking.registerGlobalReceiver(MapBookNetwork.SetRenderModePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();
            server.execute(() -> {
                if (!canEdit(server, player)) {
                    syncToPlayer(server, player);
                    return;
                }
                MapRenderMode next = payload.enhanced() ? MapRenderMode.ENHANCED : MapRenderMode.VANILLA;
                MapRenderMode.setDefaultMode(next);
                save();
                broadcast(server);
            });
        });
    }

    public static boolean canEdit(MinecraftServer server, ServerPlayer player) {
        return server.isSingleplayer() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    public static void syncToPlayer(MinecraftServer server, ServerPlayer player) {
        boolean enhanced = MapRenderMode.getDefaultMode() == MapRenderMode.ENHANCED;
        ServerPlayNetworking.send(player, new MapBookNetwork.RenderModeSyncPayload(enhanced, canEdit(server, player)));
    }

    public static void broadcast(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            syncToPlayer(server, player);
        }
    }

    public static void load() {
        Path path = MapColorConfig.configDir().resolve(FILE_NAME);
        if (!Files.exists(path)) {
            MapRenderMode.setDefaultMode(MapRenderMode.ENHANCED);
            save();
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                JsonObject obj = parsed.getAsJsonObject();
                JsonElement modeEl = obj.get("render_mode");
                if (modeEl != null && modeEl.isJsonPrimitive()) {
                    String raw = modeEl.getAsString().trim().toLowerCase(Locale.ROOT);
                    if ("vanilla".equals(raw)) {
                        MapRenderMode.setDefaultMode(MapRenderMode.VANILLA);
                        return;
                    }
                }
            }
            MapRenderMode.setDefaultMode(MapRenderMode.ENHANCED);
        } catch (IOException | RuntimeException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not read {}, defaulting to enhanced render mode", path, e);
            MapRenderMode.setDefaultMode(MapRenderMode.ENHANCED);
        }
    }

    public static void save() {
        Path dir = MapColorConfig.configDir();
        Path path = dir.resolve(FILE_NAME);
        JsonObject obj = new JsonObject();
        obj.addProperty("render_mode", MapRenderMode.getDefaultMode() == MapRenderMode.ENHANCED ? "enhanced" : "vanilla");
        try {
            Files.createDirectories(dir);
            Files.writeString(path, GSON.toJson(obj) + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not save {}", path, e);
        }
    }
}
