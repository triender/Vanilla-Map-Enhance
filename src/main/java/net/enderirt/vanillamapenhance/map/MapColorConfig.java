package net.enderirt.vanillamapenhance.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.context.CommandContext;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.map.MapColorRulesParser.Layer;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.enderirt.vanillamapenhance.mapbook.MapTileRepainter;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads map color profiles and keeps the active one in {@link MapColorEnhancer}.
 *
 * <ul>
 *   <li>Built-in defaults: {@code vanilla_map_enhance/map_colors/default.json} inside the mod jar.</li>
 *   <li>Player overrides: {@code config/vanilla_map_enhance/colors.json}, evaluated before the defaults.</li>
 *   <li>Reference copy of the defaults: {@code config/vanilla_map_enhance/colors.default.json}
 *       (rewritten on every load, edits there are lost).</li>
 * </ul>
 *
 * Reloads on server start, on {@code /reload}, and on {@code /vme reload}.
 */
public final class MapColorConfig {
    public static final String DEFAULT_PROFILE = "default";
    private static final String BUNDLED_DIR = "vanilla_map_enhance/map_colors/";
    private static final String USER_FILE = "colors.json";
    private static final String REFERENCE_FILE = "colors.default.json";
    private static final int MAX_WARNINGS_IN_CHAT = 8;

    /** Plain JSON (no comments): the format is documented in the README. */
    private static final String USER_TEMPLATE = """
            {
              "replace_defaults": false,
              "skip": [],
              "unskip": [],
              "rules": []
            }
            """;

    private static final Map<String, MapColorRules> BUNDLED_CACHE = new ConcurrentHashMap<>();
    private static volatile @Nullable HolderLookup<Biome> biomeLookup;

    private MapColorConfig() {
    }

    public record ReloadResult(int rules, int skips, List<String> warnings) {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(MapColorConfig::reload);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> reload(server));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("vme")
                        .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.literal("reload").executes(MapColorConfig::runReloadCommand))
                        .then(Commands.literal("repaint").executes(MapColorConfig::runRepaintCommand))
                )
        );
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve(VanillaMapEnhanceMod.MOD_ID);
    }

    public static ReloadResult reload(MinecraftServer server) {
        List<String> warnings = new ArrayList<>();
        biomeLookup = server.registryAccess().lookupOrThrow(Registries.BIOME);
        BUNDLED_CACHE.clear();

        Path dir = configDir();
        writeReferenceCopy(dir);
        ensureUserTemplate(dir);

        List<Layer> layers = new ArrayList<>();
        JsonObject user = readUserConfig(dir.resolve(USER_FILE), warnings);
        boolean replaceDefaults = false;
        if (user != null) {
            layers.add(new Layer(USER_FILE, user));
            JsonElement replace = user.get("replace_defaults");
            replaceDefaults = replace != null && replace.isJsonPrimitive() && replace.getAsBoolean();
        }
        JsonObject defaults = readBundled(DEFAULT_PROFILE);
        if (!replaceDefaults && defaults != null) {
            layers.add(new Layer(DEFAULT_PROFILE, defaults));
        }

        MapColorRules rules = MapColorRulesParser.parse(layers, biomeLookup, warnings);
        MapColorEnhancer.setGlobalRules(rules);
        warnings.forEach(warning -> VanillaMapEnhanceMod.LOGGER.warn("[map colors] {}", warning));
        VanillaMapEnhanceMod.LOGGER.info("Loaded map colors: {} rules, {} skipped blocks", rules.ruleCount(), rules.skipCount());
        return new ReloadResult(rules.ruleCount(), rules.skipCount(), List.copyOf(warnings));
    }

    /**
     * Returns a standalone profile bundled in the jar ({@code vanilla_map_enhance/map_colors/<name>.json}),
     * compiled lazily and cached until the next reload. Used by debug comparison books.
     */
    public static MapColorRules bundled(String name) {
        return BUNDLED_CACHE.computeIfAbsent(name, key -> {
            JsonObject json = readBundled(key);
            if (json == null) {
                return MapColorRules.EMPTY;
            }
            List<String> warnings = new ArrayList<>();
            MapColorRules rules = MapColorRulesParser.parse(List.of(new Layer(key, json)), biomeLookup, warnings);
            warnings.forEach(warning -> VanillaMapEnhanceMod.LOGGER.warn("[map colors] {}", warning));
            return rules;
        });
    }

    private static int runReloadCommand(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ReloadResult result = reload(source.getServer());
        source.sendSuccess(() -> Component.translatable(
                "commands.vanilla_map_enhance.reload.success", result.rules(), result.skips()
        ).withStyle(ChatFormatting.GREEN), true);

        List<String> warnings = result.warnings();
        if (!warnings.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "commands.vanilla_map_enhance.reload.warnings", warnings.size()
            ).withStyle(ChatFormatting.YELLOW), false);
            warnings.stream()
                    .limit(MAX_WARNINGS_IN_CHAT)
                    .forEach(warning -> source.sendSuccess(
                            () -> Component.literal(" - " + warning).withStyle(ChatFormatting.YELLOW), false));
        }
        return result.rules();
    }

    private static int runRepaintCommand(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("commands.vanilla_map_enhance.repaint.player_only"));
            return 0;
        }

        Set<Integer> seenBookIds = new HashSet<>();
        int totalQueued = 0;
        int booksFound = 0;

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!(stack.getItem() instanceof MapBookItem bookItem)) {
                continue;
            }
            int bookId = MapBookItem.getBookId(stack);
            if (bookId < 0 || !seenBookIds.add(bookId)) {
                continue;
            }
            booksFound++;
            totalQueued += MapTileRepainter.enqueueBook(player, bookId, bookItem.getRenderMode());
        }

        if (booksFound == 0) {
            source.sendFailure(Component.translatable("commands.vanilla_map_enhance.repaint.no_book"));
            return 0;
        }
        if (totalQueued == 0) {
            source.sendSuccess(
                    () -> Component.translatable("commands.vanilla_map_enhance.repaint.nothing")
                            .withStyle(ChatFormatting.YELLOW),
                    false
            );
            return 0;
        }

        int finalQueued = totalQueued;
        source.sendSuccess(
                () -> Component.translatable("commands.vanilla_map_enhance.repaint.queued", finalQueued)
                        .withStyle(ChatFormatting.GREEN),
                false
        );
        return finalQueued;
    }

    private static @Nullable JsonObject readUserConfig(Path path, List<String> warnings) {
        if (!Files.exists(path)) {
            return null;
        }
        try {
            return MapColorRulesParser.parseStrictObject(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            warnings.add(USER_FILE + " could not be read, using built-in colors only: " + e.getMessage());
            return null;
        }
    }

    private static @Nullable JsonObject readBundled(String name) {
        Optional<Path> path = bundledPath(name);
        if (path.isEmpty()) {
            VanillaMapEnhanceMod.LOGGER.error("Missing bundled map color profile '{}'", name);
            return null;
        }
        try {
            return MapColorRulesParser.parseStrictObject(Files.readString(path.get(), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            VanillaMapEnhanceMod.LOGGER.error("Invalid bundled map color profile '{}'", name, e);
            return null;
        }
    }

    private static Optional<Path> bundledPath(String name) {
        return FabricLoader.getInstance()
                .getModContainer(VanillaMapEnhanceMod.MOD_ID)
                .flatMap(container -> container.findPath(BUNDLED_DIR + name + ".json"));
    }

    private static void ensureUserTemplate(Path dir) {
        Path path = dir.resolve(USER_FILE);
        if (Files.exists(path)) {
            return;
        }
        try {
            Files.createDirectories(dir);
            Files.writeString(path, USER_TEMPLATE, StandardCharsets.UTF_8);
        } catch (IOException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not create {}", path, e);
        }
    }

    private static void writeReferenceCopy(Path dir) {
        Optional<Path> source = bundledPath(DEFAULT_PROFILE);
        if (source.isEmpty()) {
            return;
        }
        Path target = dir.resolve(REFERENCE_FILE);
        try {
            byte[] content = Files.readAllBytes(source.get());
            if (Files.exists(target) && Arrays.equals(content, Files.readAllBytes(target))) {
                return;
            }
            Files.createDirectories(dir);
            Files.write(target, content);
        } catch (IOException e) {
            VanillaMapEnhanceMod.LOGGER.warn("Could not write {}", target, e);
        }
    }
}
