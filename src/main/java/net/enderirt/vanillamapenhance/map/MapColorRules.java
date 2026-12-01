package net.enderirt.vanillamapenhance.map;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Immutable, compiled map color profile (built by {@link MapColorRulesParser} from JSON).
 *
 * <p>Rules are evaluated top to bottom. For each field ({@code color}, {@code darken},
 * {@code brightness}) the first matching rule that sets that field wins. Matching per
 * {@link BlockState} is resolved once and cached, so per-pixel cost is a single map lookup
 * plus a short scan of the rules that apply to that state.
 */
public final class MapColorRules {
    public static final MapColorRules EMPTY = new MapColorRules(List.of(), List.of(), List.of(), true);

    private final List<BlockMatcher> skip;
    private final List<BlockMatcher> unskip;
    private final List<Rule> rules;
    private final boolean slopeShading;
    private final Map<BlockState, StateRules> cache = new ConcurrentHashMap<>();

    MapColorRules(List<BlockMatcher> skip, List<BlockMatcher> unskip, List<Rule> rules, boolean slopeShading) {
        this.skip = List.copyOf(skip);
        this.unskip = List.copyOf(unskip);
        this.rules = List.copyOf(rules);
        this.slopeShading = slopeShading;
    }

    /** Profile without any rule, used by tests and as a safe fallback. */
    public static MapColorRules empty(boolean slopeShading) {
        return slopeShading ? EMPTY : new MapColorRules(List.of(), List.of(), List.of(), false);
    }

    public boolean slopeShading() {
        return this.slopeShading;
    }

    public int ruleCount() {
        return this.rules.size();
    }

    public int skipCount() {
        return this.skip.size();
    }

    /** Whether the downward surface scan should look through this block. */
    public boolean isSkipped(BlockState state) {
        return forState(state).skip();
    }

    /** Color used only by the surface scan to decide whether a vanilla-transparent block becomes visible. */
    public @Nullable MapColor scanColor(BlockState state) {
        return forState(state).scanColor();
    }

    /** Forced brightness for this block (applies to the whole column it is scanned in). */
    public MapColor.@Nullable Brightness brightness(BlockState state) {
        return forState(state).brightness();
    }

    /** Whether any rule for this block depends on the biome (lets callers skip the biome lookup). */
    public boolean needsBiome(BlockState state) {
        return forState(state).needsBiome();
    }

    public MapColor color(BlockState state, @Nullable Holder<Biome> biome, MapColor fallback) {
        for (Rule rule : forState(state).rules()) {
            if (rule.color() != null && rule.matchesBiome(biome)) {
                return rule.color();
            }
        }
        return fallback;
    }

    public int darkenSteps(BlockState state, @Nullable Holder<Biome> biome) {
        for (Rule rule : forState(state).rules()) {
            if (rule.darken() != null && rule.matchesBiome(biome)) {
                return rule.darken();
            }
        }
        return 0;
    }

    private StateRules forState(BlockState state) {
        return this.cache.computeIfAbsent(state, this::compute);
    }

    private StateRules compute(BlockState state) {
        boolean skipped = !anyMatch(this.unskip, state) && anyMatch(this.skip, state);
        MapColor scanColor = null;
        MapColor.Brightness brightness = null;
        boolean needsBiome = false;
        List<Rule> matching = new ArrayList<>();
        for (Rule rule : this.rules) {
            if (!anyMatch(rule.blocks(), state)) {
                continue;
            }
            boolean biomeIndependent = rule.biomes().isEmpty();
            if (biomeIndependent && scanColor == null) {
                scanColor = rule.color();
            }
            if (biomeIndependent && brightness == null) {
                brightness = rule.brightness();
            }
            if (rule.color() != null || rule.darken() != null) {
                matching.add(rule);
                needsBiome |= !biomeIndependent;
            }
        }
        return new StateRules(skipped, scanColor, brightness, needsBiome, List.copyOf(matching));
    }

    private static boolean anyMatch(List<BlockMatcher> matchers, BlockState state) {
        for (BlockMatcher matcher : matchers) {
            if (matcher.matches(state)) {
                return true;
            }
        }
        return false;
    }

    private record StateRules(
            boolean skip,
            @Nullable MapColor scanColor,
            MapColor.@Nullable Brightness brightness,
            boolean needsBiome,
            List<Rule> rules
    ) {
    }

    /**
     * Matches a block id or block tag, optionally restricted to block state property values
     * ({@code minecraft:redstone_lamp[lit=true]}, {@code minecraft:leaf_litter[segment_amount=1|2]}).
     */
    record BlockMatcher(@Nullable Block block, @Nullable TagKey<Block> tag, Map<String, Set<String>> properties) {
        boolean matches(BlockState state) {
            boolean typeMatches = this.block != null ? state.is(this.block) : this.tag != null && state.is(this.tag);
            if (!typeMatches) {
                return false;
            }
            for (Map.Entry<String, Set<String>> entry : this.properties.entrySet()) {
                Property<?> property = state.getBlock().getStateDefinition().getProperty(entry.getKey());
                if (property == null || !entry.getValue().contains(valueName(state, property))) {
                    return false;
                }
            }
            return true;
        }

        private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
            return property.getName(state.getValue(property));
        }
    }

    record Rule(
            List<BlockMatcher> blocks,
            List<Predicate<Holder<Biome>>> biomes,
            @Nullable MapColor color,
            @Nullable Integer darken,
            MapColor.@Nullable Brightness brightness
    ) {
        boolean matchesBiome(@Nullable Holder<Biome> biome) {
            if (this.biomes.isEmpty()) {
                return true;
            }
            if (biome == null) {
                return false;
            }
            for (Predicate<Holder<Biome>> matcher : this.biomes) {
                if (matcher.test(biome)) {
                    return true;
                }
            }
            return false;
        }
    }
}
