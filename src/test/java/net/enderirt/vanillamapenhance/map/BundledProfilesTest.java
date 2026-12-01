package net.enderirt.vanillamapenhance.map;

import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Compiles the bundled profiles against the vanilla block registry so typos in block ids,
 * properties, colors or keys fail the build. Biome ids and block tags are not validated here:
 * unit tests load no data pack, so no tag exists yet.
 */
class BundledProfilesTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void defaultProfileCompilesWithoutWarnings() throws IOException {
        List<String> warnings = new ArrayList<>();
        MapColorRules rules = compile("default", warnings);
        assertEquals(List.of(), warnings);
        assertTrue(rules.slopeShading());
        assertTrue(rules.ruleCount() > 0);

        // Spot checks of block-only rules (biome rules need a world registry)
        assertTrue(rules.isSkipped(Blocks.SHORT_GRASS.defaultBlockState()));
        assertFalse(rules.isSkipped(Blocks.GRASS_BLOCK.defaultBlockState()));
        assertEquals(MapColor.PODZOL, rules.scanColor(Blocks.TERRACOTTA.defaultBlockState()));
        assertEquals(MapColor.Brightness.LOWEST, rules.brightness(Blocks.TINTED_GLASS.defaultBlockState()));
        assertEquals(MapColor.Brightness.HIGH, rules.brightness(Blocks.LAVA.defaultBlockState()));
        assertEquals(MapColor.COLOR_ORANGE, rules.color(Blocks.LAVA.defaultBlockState(), null, MapColor.FIRE));
        assertEquals(MapColor.SAND, rules.color(
                Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true), null, MapColor.NONE));
        assertEquals(MapColor.TERRACOTTA_ORANGE, rules.color(
                Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, false), null, MapColor.NONE));
        assertEquals(MapColor.COLOR_BLUE, rules.color(Blocks.WATER.defaultBlockState(), null, MapColor.WATER));
        assertTrue(rules.needsBiome(Blocks.WATER.defaultBlockState()));
        assertFalse(rules.needsBiome(Blocks.STONE.defaultBlockState()));
        assertEquals(1, rules.darkenSteps(Blocks.ICE.defaultBlockState(), null));
        assertTrue(rules.isSkipped(Blocks.DEAD_BUSH.defaultBlockState()));
        assertTrue(rules.isSkipped(Blocks.TALL_DRY_GRASS.defaultBlockState()));
        assertEquals(MapColor.WARPED_NYLIUM, rules.color(Blocks.SPRUCE_LEAVES.defaultBlockState(), null, MapColor.PLANT));
        assertEquals(2, rules.darkenSteps(Blocks.SPRUCE_LEAVES.defaultBlockState(), null));
        assertEquals(MapColor.COLOR_GREEN, rules.color(Blocks.BIRCH_LEAVES.defaultBlockState(), null, MapColor.PLANT));
        assertEquals(1, rules.darkenSteps(Blocks.BIRCH_LEAVES.defaultBlockState(), null));
        assertEquals(MapColor.EMERALD, rules.color(Blocks.JUNGLE_LEAVES.defaultBlockState(), null, MapColor.PLANT));
        assertEquals(MapColor.PLANT, rules.color(Blocks.DARK_OAK_LEAVES.defaultBlockState(), null, MapColor.PLANT));
        assertEquals(1, rules.darkenSteps(Blocks.DARK_OAK_LEAVES.defaultBlockState(), null));
    }

    @Test
    void debugProfilesCompileWithoutWarningsWhenPresent() throws IOException {
        if (BundledProfilesTest.class.getResource(path("green_jab")) == null) {
            return; // debug resources are only on the classpath with -PenableDebugTools=true
        }
        List<String> warnings = new ArrayList<>();
        MapColorRules rules = compile("green_jab", warnings);
        assertEquals(List.of(), warnings);
        assertFalse(rules.slopeShading());
    }

    private static MapColorRules compile(String name, List<String> warnings) throws IOException {
        try (InputStream in = BundledProfilesTest.class.getResourceAsStream(path(name))) {
            assertNotNull(in, "missing profile " + name);
            JsonObject json = MapColorRulesParser.parseStrictObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            MapColorRules rules = MapColorRulesParser.parse(List.of(new MapColorRulesParser.Layer(name, json)), null, warnings);
            warnings.removeIf(warning -> warning.contains("unknown block tag"));
            return rules;
        }
    }

    private static String path(String name) {
        return "/vanilla_map_enhance/map_colors/" + name + ".json";
    }
}
