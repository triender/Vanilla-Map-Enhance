package net.enderirt.vanillamapenhance.map;

import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapColorEnhancerTest {

    @Test
    void forcedBrightnessTakesPrecedenceOverBaseAndDarkening() {
        assertEquals(
                MapColor.Brightness.LOWEST,
                MapColorEnhancer.resolveBrightness(MapColor.Brightness.HIGH, MapColor.Brightness.LOWEST, 1)
        );
        assertEquals(
                MapColor.Brightness.LOW,
                MapColorEnhancer.resolveBrightness(MapColor.Brightness.HIGH, MapColor.Brightness.LOW, 1)
        );
        assertEquals(
                MapColor.Brightness.NORMAL,
                MapColorEnhancer.resolveBrightness(MapColor.Brightness.LOWEST, MapColor.Brightness.NORMAL, 0)
        );
        assertEquals(
                MapColor.Brightness.HIGH,
                MapColorEnhancer.resolveBrightness(MapColor.Brightness.LOWEST, MapColor.Brightness.HIGH, 2)
        );
    }

    @Test
    void darkenStepsDownMonotonicallyWithoutWrapping() {
        assertEquals(MapColor.Brightness.NORMAL, MapColorEnhancer.darken(MapColor.Brightness.HIGH));
        assertEquals(MapColor.Brightness.LOW, MapColorEnhancer.darken(MapColor.Brightness.NORMAL));
        assertEquals(MapColor.Brightness.LOWEST, MapColorEnhancer.darken(MapColor.Brightness.LOW));
        assertEquals(MapColor.Brightness.LOWEST, MapColorEnhancer.darken(MapColor.Brightness.LOWEST));
    }

    @Test
    void multiStepDarkenClampsSwampWaterToLowAndLowest() {
        assertEquals(MapColor.Brightness.LOW, MapColorEnhancer.resolveBrightness(MapColor.Brightness.HIGH, null, 2));
        assertEquals(MapColor.Brightness.LOWEST, MapColorEnhancer.resolveBrightness(MapColor.Brightness.NORMAL, null, 2));
        assertEquals(MapColor.Brightness.LOWEST, MapColorEnhancer.resolveBrightness(MapColor.Brightness.LOW, null, 2));
    }

    @Test
    void resolveBrightnessPassesThroughWithoutOverrides() {
        for (MapColor.Brightness brightness : MapColor.Brightness.values()) {
            assertEquals(brightness, MapColorEnhancer.resolveBrightness(brightness, null, 0));
        }
    }

    @Test
    void resolveWaterCheckColorUsesDominantColorOnlyWhenWaterDepthIsPositive() {
        assertEquals(MapColor.DIAMOND, MapColorEnhancer.resolveWaterCheckColor(3, MapColor.DIAMOND, MapColor.WATER));
        assertEquals(MapColor.WATER, MapColorEnhancer.resolveWaterCheckColor(0, MapColor.DIAMOND, MapColor.WATER));
        assertEquals(MapColor.WATER, MapColorEnhancer.resolveWaterCheckColor(4, null, MapColor.WATER));
    }

    @Test
    void renderModeRunWithScopesAndRestoresEvenOnException() {
        assertEquals(MapRenderMode.ENHANCED, MapRenderMode.current());
        assertTrue(MapColorEnhancer.isSlopeShadingEnabled());

        MapRenderMode.runWith(MapRenderMode.VANILLA, () -> {
            assertEquals(MapRenderMode.VANILLA, MapRenderMode.current());
            assertFalse(MapColorEnhancer.isSlopeShadingEnabled());
            MapRenderMode.runWith(MapRenderMode.ENHANCED, () -> {
                assertEquals(MapRenderMode.ENHANCED, MapRenderMode.current());
                assertTrue(MapColorEnhancer.isSlopeShadingEnabled());
            });
            assertEquals(MapRenderMode.VANILLA, MapRenderMode.current());
        });
        assertEquals(MapRenderMode.ENHANCED, MapRenderMode.current());

        assertThrows(IllegalStateException.class, () ->
                MapRenderMode.runWith(MapRenderMode.VANILLA, () -> {
                    throw new IllegalStateException("boom");
                })
        );
        assertEquals(MapRenderMode.ENHANCED, MapRenderMode.current());
    }

    @Test
    void scopedRulesControlSlopeShadingAndRestore() {
        MapColorRules flat = MapColorRules.empty(false);

        assertTrue(MapColorEnhancer.isSlopeShadingEnabled());
        MapColorEnhancer.runWithRules(flat, () -> {
            assertFalse(MapColorEnhancer.isSlopeShadingEnabled());
            MapColorEnhancer.runWithRules(null, () -> assertFalse(MapColorEnhancer.isSlopeShadingEnabled()));
        });
        assertTrue(MapColorEnhancer.isSlopeShadingEnabled());
    }
}
