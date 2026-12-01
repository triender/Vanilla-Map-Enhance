package net.enderirt.vanillamapenhance.map;

import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.function.DoublePredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Syntax tests that do not need a bootstrapped Minecraft registry. */
class MapColorRulesParserTest {

    @Test
    void parsesPlainBlockIdWithDefaultNamespace() {
        MapColorRulesParser.BlockSpec spec = MapColorRulesParser.parseBlockSpec("lava");
        assertFalse(spec.tag());
        assertEquals("minecraft:lava", spec.id().toString());
        assertTrue(spec.properties().isEmpty());
    }

    @Test
    void parsesTagAndModdedIds() {
        MapColorRulesParser.BlockSpec tag = MapColorRulesParser.parseBlockSpec("#minecraft:rails");
        assertTrue(tag.tag());
        assertEquals("minecraft:rails", tag.id().toString());

        MapColorRulesParser.BlockSpec modded = MapColorRulesParser.parseBlockSpec("  othermod:blue_moss ");
        assertEquals("othermod:blue_moss", modded.id().toString());
    }

    @Test
    void parsesPropertiesWithAlternatives() {
        MapColorRulesParser.BlockSpec spec =
                MapColorRulesParser.parseBlockSpec("minecraft:leaf_litter[segment_amount=1|2, facing=north]");
        assertEquals(
                Map.of("segment_amount", Set.of("1", "2"), "facing", Set.of("north")),
                spec.properties()
        );
    }

    @Test
    void rejectsMalformedSpecs() {
        assertThrows(IllegalArgumentException.class, () -> MapColorRulesParser.parseBlockSpec("minecraft:lamp[lit]"));
        assertThrows(IllegalArgumentException.class, () -> MapColorRulesParser.parseBlockSpec("minecraft:lamp[lit=true"));
        assertThrows(IllegalArgumentException.class, () -> MapColorRulesParser.parseBlockSpec("Not Valid!"));
    }

    @Test
    void acceptsOnlyStandardJson() {
        assertEquals(2, MapColorRulesParser.parseStrictObject("{ \"skip\": [], \"rules\": [] }").size());

        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("// note\n{}"));
        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("{ /* note */ }"));
        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("{ \"rules\": [], }"));
        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("{ rules: [] }"));
        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("{} {}"));
        assertThrows(JsonParseException.class, () -> MapColorRulesParser.parseStrictObject("[]"));
    }

    @Test
    void parsesTemperatureConditions() {
        DoublePredicate cold = MapColorRulesParser.parseTemperature("temperature<=0.3");
        assertNotNull(cold);
        assertTrue(cold.test(0.3));
        assertTrue(cold.test(-0.5));
        assertFalse(cold.test(0.31));

        DoublePredicate hot = MapColorRulesParser.parseTemperature("temperature > 1");
        assertNotNull(hot);
        assertTrue(hot.test(2.0));
        assertFalse(hot.test(1.0));

        assertNull(MapColorRulesParser.parseTemperature("minecraft:swamp"));
        assertNull(MapColorRulesParser.parseTemperature("temperature==1"));
    }
}
