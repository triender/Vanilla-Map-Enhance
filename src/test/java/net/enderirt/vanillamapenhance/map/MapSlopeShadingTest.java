package net.enderirt.vanillamapenhance.map;

import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapSlopeShadingTest {

    @Test
    void flatAndGrazingDiagonalTerrainStayNormal() {
        assertEquals(MapColor.Brightness.NORMAL, MapSlopeShading.resolveLandSlopeBrightness(64, 64, 64, 1));
        assertEquals(MapColor.Brightness.NORMAL, MapSlopeShading.resolveLandSlopeBrightness(64, 63, 65, 1));
        assertEquals(MapColor.Brightness.NORMAL, MapSlopeShading.resolveLandSlopeBrightness(64, 65, 63, 1));
    }

    @Test
    void northAndWestFacingOneBlockStepsHighlightCrisply() {
        // Rising going South (faces North toward light)
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveLandSlopeBrightness(65, 64, 65, 1));
        // Rising going East (faces West toward light — vanilla missed this axis completely)
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveLandSlopeBrightness(65, 65, 64, 1));
        // Rising on both axes (faces Northwest)
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveLandSlopeBrightness(65, 64, 64, 1));
    }

    @Test
    void southAndEastDropsUseLowForGentleSlopesAndLowestForSteepCliffs() {
        // 1-2 block drops -> LOW
        assertEquals(MapColor.Brightness.LOW, MapSlopeShading.resolveLandSlopeBrightness(63, 64, 63, 1));
        assertEquals(MapColor.Brightness.LOW, MapSlopeShading.resolveLandSlopeBrightness(63, 63, 64, 1));
        assertEquals(MapColor.Brightness.LOW, MapSlopeShading.resolveLandSlopeBrightness(62, 64, 62, 1));
        assertEquals(MapColor.Brightness.LOW, MapSlopeShading.resolveLandSlopeBrightness(63, 64, 64, 1));

        // 3+ block drop on either axis or 2+ diagonal drop -> LOWEST (uses 4th vanilla brightness tier)
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveLandSlopeBrightness(61, 64, 61, 1));
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveLandSlopeBrightness(61, 61, 64, 1));
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveLandSlopeBrightness(62, 64, 64, 1));
    }

    @Test
    void unloadedNeighborHeightFallsBackGracefullyWithoutFakeCliff() {
        assertEquals(MapColor.Brightness.NORMAL, MapSlopeShading.resolveLandSlopeBrightness(64, Double.NaN, Double.NaN, 1));
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveLandSlopeBrightness(65, 64, Double.NaN, 1));
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveLandSlopeBrightness(60, Double.NaN, 64, 1));
    }

    @Test
    void waterDepthUsesAllFourVanillaBrightnessLevels() {
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveWaterBrightness(1, 0, 0));
        assertEquals(MapColor.Brightness.HIGH, MapSlopeShading.resolveWaterBrightness(2, 1, 0));
        assertEquals(MapColor.Brightness.NORMAL, MapSlopeShading.resolveWaterBrightness(5, 0, 0));
        assertEquals(MapColor.Brightness.LOW, MapSlopeShading.resolveWaterBrightness(12, 0, 0));
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveWaterBrightness(18, 0, 0));
        assertEquals(MapColor.Brightness.LOWEST, MapSlopeShading.resolveWaterBrightness(25, 1, 0));
    }

    @Test
    void heightColumnCacheReusesConsecutiveWestColumnAndInvalidatesOnColumnJumps() {
        MapSlopeShading.HeightColumnCache cache = new MapSlopeShading.HeightColumnCache();

        // Priming row pz = -1 on column 10
        assertFalse(cache.hasConsecutiveNorth(10, -1));
        assertTrue(Double.isNaN(cache.getCachedWestHeight(10, -1)));
        cache.recordHeight(10, -1, 63.0);

        // Row pz = 0 on column 10 has consecutive North from pz = -1
        assertTrue(cache.hasConsecutiveNorth(10, 0));
        cache.recordHeight(10, 0, 64.0);
        cache.recordHeight(10, 2, 70.0); // row 1 intentionally skipped (e.g. empty chunk)

        // Consecutive column 11 reuses column 10 heights and returns NaN for skipped rows
        assertFalse(cache.hasConsecutiveNorth(11, 0));
        assertEquals(64.0, cache.getCachedWestHeight(11, 0));
        assertTrue(Double.isNaN(cache.getCachedWestHeight(11, 1)));
        assertEquals(70.0, cache.getCachedWestHeight(11, 2));
        cache.recordHeight(11, 0, 66.0);

        // Non-consecutive jump (vanilla 1-in-16 stride: column 11 -> column 27) invalidates West cache
        assertTrue(Double.isNaN(cache.getCachedWestHeight(27, 0)));
    }
}
