package net.enderirt.vanillamapenhance.mapbook;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapGridMathTest {

    @Test
    void gridCoordMatchesVanillaScaleZeroAlignment() {
        assertEquals(0, MapGridMath.toGridCoord(0));
        assertEquals(0, MapGridMath.toGridCoord(63));
        assertEquals(0, MapGridMath.toGridCoord(-64));
        assertEquals(1, MapGridMath.toGridCoord(64));
        assertEquals(1, MapGridMath.toGridCoord(191));
        assertEquals(-1, MapGridMath.toGridCoord(-65));
        assertEquals(-1, MapGridMath.toGridCoord(-192));

        assertEquals(0, MapGridMath.gridToCenter(0));
        assertEquals(128, MapGridMath.gridToCenter(1));
        assertEquals(-128, MapGridMath.gridToCenter(-1));
    }

    @Test
    void distanceToTileEdgeIsNonPositiveInsideAndPositiveOutside() {
        assertTrue(MapGridMath.distanceToTileEdge(0, 0, 0.0, 0.0) < 0.0);
        assertEquals(0.0, MapGridMath.distanceToTileEdge(0, 0, 64.0, 0.0), 1e-6);
        assertEquals(36.0, MapGridMath.distanceToTileEdge(0, 0, 100.0, 20.0), 1e-6);
        assertEquals(10.0, MapGridMath.distanceToTileEdge(128, -128, 128.0, -202.0), 1e-6);
    }

    @Test
    void isTileVisiblePerformsViewportFrustumCulling() {
        // Screen 400x300, centered on origin (pan=0, zoom=1) -> tile (0,0) covers [136..264, 86..214]
        assertTrue(MapGridMath.isTileVisible(0, 0, 0.0f, 0.0f, 1.0f, 400, 300));
        // Tile far off-screen to the right (centerX = 1024 -> screenX = 1160..1288)
        assertFalse(MapGridMath.isTileVisible(1024, 0, 0.0f, 0.0f, 1.0f, 400, 300));
        // Tile far off-screen above (centerZ = -512 -> screenY = -426..-298)
        assertFalse(MapGridMath.isTileVisible(0, -512, 0.0f, 0.0f, 1.0f, 400, 300));
    }

    @Test
    void zoomStepIsReversibleAdditiveAndClamped() {
        float zoomedIn = MapGridMath.zoomStep(1.0f, -1.0f);
        assertTrue(zoomedIn > 1.0f);
        float back = MapGridMath.zoomStep(zoomedIn, 1.0f);
        assertEquals(1.0f, back, 1e-5f);

        // Two sequential notches match one double-strength scroll, and larger scroll zooms more
        float twoSequential = MapGridMath.zoomStep(zoomedIn, -1.0f);
        float oneDouble = MapGridMath.zoomStep(1.0f, -2.0f);
        assertEquals(twoSequential, oneDouble, 1e-5f);
        assertTrue(oneDouble > zoomedIn);

        assertEquals(MapGridMath.MIN_ZOOM, MapGridMath.zoomStep(MapGridMath.MIN_ZOOM, 10.0f));
        assertEquals(MapGridMath.MAX_ZOOM, MapGridMath.zoomStep(MapGridMath.MAX_ZOOM, -10.0f));
    }

    @Test
    void shouldAutoCreateTileCoversAdjacentCellsWithinRenderRadius() {
        // Player near SE corner of (0,0) at (50, 50): adjacent (1,0), (0,1), and diagonal (1,1) are within 112 blocks
        assertTrue(MapGridMath.shouldAutoCreateTile(0, 0, 50.0, 50.0));
        assertTrue(MapGridMath.shouldAutoCreateTile(1, 0, 50.0, 50.0));
        assertTrue(MapGridMath.shouldAutoCreateTile(0, 1, 50.0, 50.0));
        assertTrue(MapGridMath.shouldAutoCreateTile(1, 1, 50.0, 50.0));
        // Opposite corner (-1, -1) edge is 114 blocks away -> should NOT auto-create prematurely
        assertFalse(MapGridMath.shouldAutoCreateTile(-1, -1, 50.0, 50.0));
    }

    @Test
    void packGridKeyDistinguishesPositiveNegativeAndBoundaryCoordinates() {
        assertEquals(MapGridMath.packGridKey(3, -5), MapGridMath.packGridKey(3, -5));
        assertNotEquals(MapGridMath.packGridKey(0, -1), MapGridMath.packGridKey(-1, -1));
        assertNotEquals(MapGridMath.packGridKey(1, -1), MapGridMath.packGridKey(0, -1));
        assertNotEquals(MapGridMath.packGridKey(-1, 0), MapGridMath.packGridKey(0, -1));
        assertNotEquals(
                MapGridMath.packGridKey(Integer.MIN_VALUE, Integer.MAX_VALUE),
                MapGridMath.packGridKey(Integer.MAX_VALUE, Integer.MIN_VALUE)
        );
    }
}
