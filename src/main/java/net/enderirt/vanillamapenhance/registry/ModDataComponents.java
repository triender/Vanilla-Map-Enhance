package net.enderirt.vanillamapenhance.registry;

import com.mojang.serialization.Codec;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;

public final class ModDataComponents {
    public static final DataComponentType<Integer> MAP_BOOK_ID = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            VanillaMapEnhanceMod.id("map_book_id"),
            DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build()
    );

    private ModDataComponents() {
    }

    public static void register() {
        // Trigger static initialization.
    }
}
