package net.enderirt.vanillamapenhance.map;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

/**
 * Entry point used by {@code MapItemMixin} and the slope sampler to apply the active
 * {@link MapColorRules} profile. Contains no color rules itself: those live in
 * {@code vanilla_map_enhance/map_colors/default.json} and the player's config (see {@link MapColorConfig}).
 *
 * <p>Default palette adapted from {@code MapItemMixin} and {@code BlocksMixin} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab), with natural savanna, ocean, and lava tones
 * tuned against visual comparisons with Xaero's World Map.
 */
public final class MapColorEnhancer {
    private static volatile MapColorRules globalRules = MapColorRules.EMPTY;
    private static final ThreadLocal<@Nullable MapColorRules> SCOPED_RULES = new ThreadLocal<>();

    private MapColorEnhancer() {
    }

    public static void setGlobalRules(MapColorRules rules) {
        globalRules = rules;
    }

    /** Runs {@code action} with {@code rules} active on this thread ({@code null} keeps the global profile). */
    public static void runWithRules(@Nullable MapColorRules rules, Runnable action) {
        if (rules == null) {
            action.run();
            return;
        }
        MapColorRules previous = SCOPED_RULES.get();
        SCOPED_RULES.set(rules);
        try {
            action.run();
        } finally {
            if (previous == null) {
                SCOPED_RULES.remove();
            } else {
                SCOPED_RULES.set(previous);
            }
        }
    }

    public static MapColorRules activeRules() {
        MapColorRules scoped = SCOPED_RULES.get();
        return scoped != null ? scoped : globalRules;
    }

    /** 2D Northwest slope shading and 4-band water depth are on for {@code ENHANCED} unless the profile disables them. */
    public static boolean isSlopeShadingEnabled() {
        return MapRenderMode.current() == MapRenderMode.ENHANCED && activeRules().slopeShading();
    }

    /**
     * Color seen by the downward surface scan, which only checks for {@link MapColor#NONE}:
     * skipped blocks become transparent, and vanilla-transparent blocks with a color rule
     * (e.g. rails) become visible.
     */
    public static MapColor resolveScanMapColor(BlockState state, MapColor original) {
        MapColorRules rules = activeRules();
        if (rules.isSkipped(state)) {
            return MapColor.NONE;
        }
        if (original == MapColor.NONE) {
            MapColor scanColor = rules.scanColor(state);
            return scanColor != null ? scanColor : original;
        }
        return original;
    }

    public static MapColor.@Nullable Brightness brightnessOverride(BlockState state) {
        return activeRules().brightness(state);
    }

    public static boolean needsBiome(BlockState state) {
        return activeRules().needsBiome(state);
    }

    public static MapColor resolveColor(BlockState state, @Nullable Holder<Biome> biome, MapColor fallback) {
        return activeRules().color(state, biome, fallback);
    }

    public static int darkenSteps(BlockState state, @Nullable Holder<Biome> biome) {
        return activeRules().darkenSteps(state, biome);
    }

    /** A forced brightness wins; otherwise {@code base} is darkened by {@code darkenSteps}. */
    public static MapColor.Brightness resolveBrightness(
            MapColor.Brightness base,
            MapColor.@Nullable Brightness override,
            int darkenSteps
    ) {
        if (override != null) {
            return override;
        }
        MapColor.Brightness result = base;
        for (int i = 0; i < darkenSteps; i++) {
            result = darken(result);
        }
        return result;
    }

    /** Steps brightness down by one shade without wrapping {@code LOWEST} back to {@code HIGH}. */
    public static MapColor.Brightness darken(MapColor.Brightness brightness) {
        return switch (brightness) {
            case HIGH -> MapColor.Brightness.NORMAL;
            case NORMAL -> MapColor.Brightness.LOW;
            case LOW, LOWEST -> MapColor.Brightness.LOWEST;
        };
    }

    /**
     * Replaces vanilla's {@code color == MapColor.WATER} check so water-depth shading also applies
     * to water recolored by biome rules.
     */
    public static MapColor resolveWaterCheckColor(int waterDepth, @Nullable MapColor dominantColor, MapColor original) {
        if (waterDepth > 0 && dominantColor != null) {
            return dominantColor;
        }
        return original;
    }
}
