package net.enderirt.vanillamapenhance.map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.enderirt.vanillamapenhance.map.MapColorRules.BlockMatcher;
import net.enderirt.vanillamapenhance.map.MapColorRules.Rule;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compiles map color profile JSON into {@link MapColorRules}.
 *
 * <pre>{@code
 * {
 *   "slope_shading": true,
 *   "skip":   ["minecraft:short_grass", "#minecraft:flowers"],
 *   "unskip": ["minecraft:fern"],
 *   "rules": [
 *     { "blocks": "minecraft:water", "biomes": ["minecraft:swamp"], "color": "color_cyan", "darken": 2 },
 *     { "blocks": "minecraft:redstone_lamp[lit=true]", "color": "sand" },
 *     { "blocks": "minecraft:tinted_glass", "brightness": "lowest" }
 *   ]
 * }
 * }</pre>
 *
 * Problems never abort loading: each invalid entry is dropped and reported in {@code warnings}.
 */
public final class MapColorRulesParser {
    private static final Pattern BLOCK_SPEC = Pattern.compile("^(#?)([^\\[\\]]+)(?:\\[([^\\[\\]]*)])?$");
    private static final Pattern TEMPERATURE = Pattern.compile("^temperature\\s*(<=|>=|<|>)\\s*(-?\\d+(?:\\.\\d+)?)$");
    private static final Set<String> RULE_KEYS = Set.of("blocks", "biomes", "color", "darken", "brightness");
    private static final int MAX_DARKEN = 3;
    private static final Map<String, MapColor> COLORS_BY_NAME = buildColorLookup();
    private static final Gson STRICT_GSON = new Gson();

    /** One JSON source; earlier layers take priority over later ones. */
    public record Layer(String name, JsonObject json) {
    }

    private MapColorRulesParser() {
    }

    /**
     * Parses standard JSON only: comments, trailing commas, unquoted keys and trailing content
     * are rejected with the line and column of the problem.
     */
    public static JsonObject parseStrictObject(String raw) {
        try (JsonReader reader = new JsonReader(new StringReader(raw))) {
            reader.setStrictness(Strictness.STRICT);
            JsonElement root = STRICT_GSON.getAdapter(JsonElement.class).read(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new JsonParseException("unexpected content after the JSON object at " + reader.getPath());
            }
            if (root == null || !root.isJsonObject()) {
                throw new JsonParseException("the file must contain a JSON object { ... }");
            }
            return root.getAsJsonObject();
        } catch (IOException e) {
            throw new JsonParseException(e.getMessage(), e);
        }
    }

    public static MapColorRules parse(List<Layer> layers, @Nullable HolderLookup<Biome> biomes, List<String> warnings) {
        List<BlockMatcher> skip = new ArrayList<>();
        List<BlockMatcher> unskip = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        Boolean slopeShading = null;

        for (Layer layer : layers) {
            JsonObject json = layer.json();
            try {
                if (slopeShading == null && json.has("slope_shading")) {
                    slopeShading = json.get("slope_shading").getAsBoolean();
                }
                skip.addAll(parseBlockList(json.get("skip"), layer.name() + " skip", warnings));
                unskip.addAll(parseBlockList(json.get("unskip"), layer.name() + " unskip", warnings));
            } catch (RuntimeException e) {
                warnings.add(layer.name() + ": invalid \"slope_shading\", \"skip\" or \"unskip\": " + e.getMessage());
            }

            JsonElement rulesJson = json.get("rules");
            if (rulesJson == null) {
                continue;
            }
            if (!rulesJson.isJsonArray()) {
                warnings.add(layer.name() + ": \"rules\" must be a list");
                continue;
            }
            JsonArray array = rulesJson.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                String context = layer.name() + " rules[" + i + "]";
                try {
                    Rule rule = parseRule(array.get(i), context, biomes, warnings);
                    if (rule != null) {
                        rules.add(rule);
                    }
                } catch (RuntimeException e) {
                    warnings.add(context + ": " + e.getMessage());
                }
            }
        }
        return new MapColorRules(skip, unskip, rules, slopeShading == null || slopeShading);
    }

    private static @Nullable Rule parseRule(
            JsonElement element,
            String context,
            @Nullable HolderLookup<Biome> biomes,
            List<String> warnings
    ) {
        if (!element.isJsonObject()) {
            warnings.add(context + ": expected an object");
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        for (String key : json.keySet()) {
            if (!RULE_KEYS.contains(key)) {
                warnings.add(context + ": unknown key \"" + key + "\" (allowed: " + RULE_KEYS + ")");
            }
        }

        List<BlockMatcher> blocks = parseBlockList(json.get("blocks"), context, warnings);
        if (blocks.isEmpty()) {
            warnings.add(context + ": no valid \"blocks\", rule ignored");
            return null;
        }

        List<Predicate<Holder<Biome>>> biomeMatchers = new ArrayList<>();
        for (String raw : stringList(json.get("biomes"))) {
            Predicate<Holder<Biome>> matcher = compileBiome(raw, context, biomes, warnings);
            if (matcher != null) {
                biomeMatchers.add(matcher);
            }
        }
        if (json.has("biomes") && biomeMatchers.isEmpty()) {
            warnings.add(context + ": no valid \"biomes\", rule ignored");
            return null;
        }

        MapColor color = json.has("color") ? parseColor(json.get("color").getAsString(), context, warnings) : null;
        Integer darken = json.has("darken") ? parseDarken(json.get("darken").getAsInt(), context, warnings) : null;
        MapColor.Brightness brightness = json.has("brightness")
                ? parseBrightness(json.get("brightness").getAsString(), context, warnings)
                : null;

        if (color == null && darken == null && brightness == null) {
            warnings.add(context + ": rule sets no \"color\", \"darken\" or \"brightness\", ignored");
            return null;
        }
        if (brightness != null && !biomeMatchers.isEmpty()) {
            warnings.add(context + ": \"brightness\" cannot depend on \"biomes\" and is ignored here");
            brightness = null;
        }
        return new Rule(List.copyOf(blocks), List.copyOf(biomeMatchers), color, darken, brightness);
    }

    private static List<BlockMatcher> parseBlockList(@Nullable JsonElement element, String context, List<String> warnings) {
        List<BlockMatcher> matchers = new ArrayList<>();
        for (String raw : stringList(element)) {
            BlockMatcher matcher = compileBlock(raw, context, warnings);
            if (matcher != null) {
                matchers.add(matcher);
            }
        }
        return matchers;
    }

    /** Accepts {@code "a"} or {@code ["a", "b"]}; anything else yields an empty list. */
    private static List<String> stringList(@Nullable JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        if (element.isJsonArray()) {
            List<String> values = new ArrayList<>();
            for (JsonElement item : element.getAsJsonArray()) {
                values.add(item.getAsString());
            }
            return values;
        }
        return List.of(element.getAsString());
    }

    // ---------------------------------------------------------------- blocks

    /** Syntax-only form of a block spec, independent of registries. */
    record BlockSpec(boolean tag, Identifier id, Map<String, Set<String>> properties) {
    }

    /**
     * Parses {@code namespace:id}, {@code #namespace:tag} and an optional
     * {@code [property=value|value2,other=value]} suffix.
     */
    static BlockSpec parseBlockSpec(String raw) {
        Matcher matcher = BLOCK_SPEC.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("invalid block \"" + raw + "\"");
        }
        Identifier id = Identifier.tryParse(matcher.group(2).trim());
        if (id == null) {
            throw new IllegalArgumentException("invalid id in \"" + raw + "\"");
        }
        Map<String, Set<String>> properties = new LinkedHashMap<>();
        String propertyList = matcher.group(3);
        if (propertyList != null && !propertyList.isBlank()) {
            for (String pair : propertyList.split(",")) {
                String[] parts = pair.split("=", 2);
                if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                    throw new IllegalArgumentException("invalid property \"" + pair.trim() + "\" in \"" + raw + "\"");
                }
                Set<String> values = new LinkedHashSet<>();
                for (String value : parts[1].split("\\|")) {
                    values.add(value.trim());
                }
                properties.put(parts[0].trim(), Set.copyOf(values));
            }
        }
        return new BlockSpec(!matcher.group(1).isEmpty(), id, Map.copyOf(properties));
    }

    private static @Nullable BlockMatcher compileBlock(String raw, String context, List<String> warnings) {
        BlockSpec spec;
        try {
            spec = parseBlockSpec(raw);
        } catch (IllegalArgumentException e) {
            warnings.add(context + ": " + e.getMessage());
            return null;
        }
        if (spec.tag()) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, spec.id());
            if (BuiltInRegistries.BLOCK.get(tag).isEmpty()) {
                warnings.add(context + ": unknown block tag \"#" + spec.id() + "\"");
            }
            return new BlockMatcher(null, tag, spec.properties());
        }
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(spec.id());
        if (block.isEmpty()) {
            warnings.add(context + ": unknown block \"" + spec.id() + "\"");
            return null;
        }
        for (Map.Entry<String, Set<String>> entry : spec.properties().entrySet()) {
            Property<?> property = block.get().getStateDefinition().getProperty(entry.getKey());
            if (property == null) {
                warnings.add(context + ": block \"" + spec.id() + "\" has no property \"" + entry.getKey() + "\"");
                return null;
            }
            for (String value : entry.getValue()) {
                if (property.getValue(value).isEmpty()) {
                    warnings.add(context + ": invalid value \"" + value + "\" for " + spec.id() + "[" + entry.getKey() + "]");
                    return null;
                }
            }
        }
        return new BlockMatcher(block.get(), null, spec.properties());
    }

    // ---------------------------------------------------------------- biomes

    /** Parses {@code temperature<=0.3}-style conditions, or returns {@code null} if {@code raw} is not one. */
    static @Nullable DoublePredicate parseTemperature(String raw) {
        Matcher matcher = TEMPERATURE.matcher(raw.trim());
        if (!matcher.matches()) {
            return null;
        }
        double limit = Double.parseDouble(matcher.group(2));
        return switch (matcher.group(1)) {
            case "<=" -> t -> t <= limit;
            case ">=" -> t -> t >= limit;
            case "<" -> t -> t < limit;
            default -> t -> t > limit;
        };
    }

    private static @Nullable Predicate<Holder<Biome>> compileBiome(
            String raw,
            String context,
            @Nullable HolderLookup<Biome> biomes,
            List<String> warnings
    ) {
        String trimmed = raw.trim();
        DoublePredicate temperature = parseTemperature(trimmed);
        if (temperature != null) {
            return holder -> temperature.test(holder.value().getBaseTemperature());
        }
        boolean isTag = trimmed.startsWith("#");
        Identifier id = Identifier.tryParse(isTag ? trimmed.substring(1) : trimmed);
        if (id == null) {
            warnings.add(context + ": invalid biome \"" + raw + "\"");
            return null;
        }
        if (isTag) {
            TagKey<Biome> tag = TagKey.create(Registries.BIOME, id);
            if (biomes != null && biomes.get(tag).isEmpty()) {
                warnings.add(context + ": unknown biome tag \"#" + id + "\"");
            }
            return holder -> holder.is(tag);
        }
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, id);
        if (biomes != null && biomes.get(key).isEmpty()) {
            warnings.add(context + ": unknown biome \"" + id + "\"");
        }
        return holder -> holder.is(key);
    }

    // ---------------------------------------------------------------- values

    private static @Nullable MapColor parseColor(String name, String context, List<String> warnings) {
        MapColor color = COLORS_BY_NAME.get(name.trim().toLowerCase(Locale.ROOT));
        if (color == null) {
            warnings.add(context + ": unknown color \"" + name + "\" (use a MapColor name such as \"color_blue\", \"podzol\")");
        }
        return color;
    }

    private static @Nullable Integer parseDarken(int steps, String context, List<String> warnings) {
        if (steps < 0 || steps > MAX_DARKEN) {
            warnings.add(context + ": \"darken\" must be between 0 and " + MAX_DARKEN);
            return null;
        }
        return steps;
    }

    private static MapColor.@Nullable Brightness parseBrightness(String name, String context, List<String> warnings) {
        try {
            return MapColor.Brightness.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            warnings.add(context + ": unknown brightness \"" + name + "\" (high, normal, low, lowest)");
            return null;
        }
    }

    /** Every public {@code MapColor} constant except {@code NONE}, keyed by lower-case field name. */
    private static Map<String, MapColor> buildColorLookup() {
        Map<String, MapColor> colors = new HashMap<>();
        for (Field field : MapColor.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != MapColor.class) {
                continue;
            }
            try {
                MapColor value = (MapColor) field.get(null);
                if (value != null && value != MapColor.NONE) {
                    colors.put(field.getName().toLowerCase(Locale.ROOT), value);
                }
            } catch (IllegalAccessException ignored) {
                // Public static fields are always accessible.
            }
        }
        return Map.copyOf(colors);
    }
}
