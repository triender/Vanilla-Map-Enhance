package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

public final class DebugItems {
    public static final String DEBUG_NAMESPACE = "vanilla_map_enhance_debug";

    public static final DebugMapBookItem VANILLA_MAP_BOOK = registerBook(
            "vanilla_map_book",
            MapRenderMode.VANILLA,
            "item.vanilla_map_enhance_debug.vanilla_map_book_empty",
            "item.vanilla_map_enhance_debug.vanilla_map_book_mode",
            ChatFormatting.GRAY
    );

    public static final DebugMapBookItem GREEN_JAB_MAP_BOOK = registerBook(
            "green_jab_map_book",
            MapRenderMode.ENHANCED,
            "green_jab",
            "item.vanilla_map_enhance_debug.green_jab_map_book_empty",
            "item.vanilla_map_enhance_debug.green_jab_map_book_mode",
            ChatFormatting.GOLD
    );

    public static final DebugMapBookItem MASTER_MAP_BOOK = registerMasterBook(
            "master_map_book",
            MapRenderMode.ENHANCED,
            "item.vanilla_map_enhance_debug.master_map_book_empty",
            "item.vanilla_map_enhance_debug.master_map_book_mode",
            ChatFormatting.AQUA
    );

    private DebugItems() {
    }

    private static DebugMapBookItem registerBook(
            String path,
            MapRenderMode renderMode,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        return registerBook(path, renderMode, null, emptyNameKey, modeTooltipKey, modeColor);
    }

    private static DebugMapBookItem registerBook(
            String path,
            MapRenderMode renderMode,
            @Nullable String colorProfile,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        Identifier id = Identifier.fromNamespaceAndPath(DEBUG_NAMESPACE, path);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(
                BuiltInRegistries.ITEM,
                id,
                new DebugMapBookItem(
                        new Item.Properties().setId(key).stacksTo(1),
                        renderMode,
                        colorProfile,
                        emptyNameKey,
                        modeTooltipKey,
                        modeColor
                )
        );
    }

    private static DebugMapBookItem registerMasterBook(
            String path,
            MapRenderMode renderMode,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        Identifier id = Identifier.fromNamespaceAndPath(DEBUG_NAMESPACE, path);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(
                BuiltInRegistries.ITEM,
                id,
                new MasterMapBookItem(
                        new Item.Properties().setId(key).stacksTo(1),
                        renderMode,
                        emptyNameKey,
                        modeTooltipKey,
                        modeColor
                )
        );
    }

    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.OP_BLOCKS)
                .register(DebugItems::addBooks);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(DebugItems::addBooks);
    }

    private static void addBooks(CreativeModeTab.Output entries) {
        entries.accept(VANILLA_MAP_BOOK);
        entries.accept(GREEN_JAB_MAP_BOOK);
        entries.accept(MASTER_MAP_BOOK);
    }
}
