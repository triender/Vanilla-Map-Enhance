package net.enderirt.vanillamapenhance.mapbook;

import net.minecraft.util.Mth;

/**
 * Pure grid, distance, viewport culling, and zoom math for scale-0 ({@code 128 x 128}) map books.
 */
public final class MapGridMath {
    public static final byte MAX_DETAIL_SCALE = 0;
    public static final int TILE_SIZE = 128;
    public static final int TILE_HALF = TILE_SIZE / 2;
    public static final double AUTO_CREATE_RADIUS = 112.0;
    public static final float MIN_ZOOM = 0.05f;
    public static final float MAX_ZOOM = 10.0f;
    public static final float ZOOM_STEP_FACTOR = 1.35f;

    private MapGridMath() {
    }

    /**
     * Converts a world block coordinate to its vanilla scale-0 map grid index.
     * Matches vanilla {@code MapItemSavedData} alignment where grid {@code 0} spans {@code [-64, 63]}
     * with center {@code 0}.
     */
    public static int toGridCoord(int blockCoord) {
        return Math.floorDiv(blockCoord + TILE_HALF, TILE_SIZE);
    }

    /**
     * Returns the vanilla map center coordinate for a scale-0 grid index.
     */
    public static int gridToCenter(int gridCoord) {
        return gridCoord * TILE_SIZE;
    }

    /**
     * Packs a 2D grid coordinate pair into a unique {@code long} key.
     */
    public static long packGridKey(int gridX, int gridZ) {
        return (((long) gridX) << 32) | (gridZ & 0xffffffffL);
    }

    /**
     * Chebyshev distance from {@code (posX, posZ)} to the edge of a scale-0 tile centered at
     * {@code (centerX, centerZ)}. Negative or zero values mean the point is inside or on the border.
     */
    public static double distanceToTileEdge(int centerX, int centerZ, double posX, double posZ) {
        return Math.max(Math.abs(posX - centerX), Math.abs(posZ - centerZ)) - TILE_HALF;
    }

    /**
     * Returns {@code true} when a player at {@code (posX, posZ)} is close enough to a scale-0
     * tile {@code (gridX, gridZ)} that the map update radius reaches into it.
     */
    public static boolean shouldAutoCreateTile(int gridX, int gridZ, double posX, double posZ) {
        return distanceToTileEdge(gridToCenter(gridX), gridToCenter(gridZ), posX, posZ) < AUTO_CREATE_RADIUS;
    }

    /**
     * Checks whether a scale-0 tile overlaps the visible screen rectangle {@code [0..screenW, 0..screenH]}.
     */
    public static boolean isTileVisible(
            int centerX,
            int centerZ,
            float panX,
            float panY,
            float zoom,
            int screenWidth,
            int screenHeight
    ) {
        float minScreenX = panX + (centerX - TILE_HALF + screenWidth / 2.0f) * zoom;
        float maxScreenX = minScreenX + TILE_SIZE * zoom;
        if (maxScreenX < 0.0f || minScreenX > screenWidth) {
            return false;
        }
        float minScreenY = panY + (centerZ - TILE_HALF + screenHeight / 2.0f) * zoom;
        float maxScreenY = minScreenY + TILE_SIZE * zoom;
        return maxScreenY >= 0.0f && minScreenY <= screenHeight;
    }

    /**
     * Drift-free exponential zoom step clamped to {@code [MIN_ZOOM, MAX_ZOOM]}.
     * Negative {@code scrollAmount} zooms in and positive {@code scrollAmount} zooms out,
     * scaling monotonically and additively across single, multi-notch, and fractional scrolls.
     */
    public static float zoomStep(float currentScale, float scrollAmount) {
        if (scrollAmount == 0.0f) {
            return Math.clamp(currentScale, MIN_ZOOM, MAX_ZOOM);
        }
        float next = (float) (currentScale * Math.pow(ZOOM_STEP_FACTOR, -scrollAmount));
        return Math.clamp(next, MIN_ZOOM, MAX_ZOOM);
    }
}
