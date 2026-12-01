package net.enderirt.vanillamapenhance.registry;

import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final Identifier MAP_BOOK_ID = VanillaMapEnhanceMod.id("map_book");
    public static final ResourceKey<Item> MAP_BOOK_KEY = ResourceKey.create(Registries.ITEM, MAP_BOOK_ID);

    public static final MapBookItem MAP_BOOK = Registry.register(
            BuiltInRegistries.ITEM,
            MAP_BOOK_ID,
            new MapBookItem(new Item.Properties().setId(MAP_BOOK_KEY).stacksTo(1))
    );

    private ModItems() {
    }

    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(MAP_BOOK));
    }
}
