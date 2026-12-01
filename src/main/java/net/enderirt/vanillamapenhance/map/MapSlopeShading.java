package net.enderirt.vanillamapenhance.map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.Arrays;

/**
 * 2D Northwest directional slope shading and 4-band water-depth shading using all four
 * vanilla {@link MapColor.Brightness} levels ({@code HIGH}, {@code NORMAL}, {@code LOW}, {@code LOWEST}).
 */
public final class MapSlopeShading {
    private static final double AXIS_WEIGHT = 0.7;
    private static final double HIGH_THRESHOLD = 0.5;
    private static final double LOW_THRESHOLD = -0.5;
    private static final double LOWEST_THRESHOLD = -2.0;

    private MapSlopeShading() {
    }

    /**
     * Sliding two-column cache of surface heights across {@code MapItem#update}'s
     * {@code (px, pz)} sweep ({@code pz} in {@code [-1, 127]}). Reuses already computed
     * West-neighbor ({@code px - 1}) heights during consecutive column updates while safely
     * returning {@link Double#NaN} whenever vanilla's 1-in-16 column stride skips columns
     * or a neighbor cell was empty.
     */
    public static final class HeightColumnCache {
        private static final int MIN_PZ = -1;
        private static final int COLUMN_SLOTS = 129;

        private double[] prevColumn = new double[COLUMN_SLOTS];
        private double[] currColumn = new double[COLUMN_SLOTS];
        private int prevColumnX = Integer.MIN_VALUE;
        private int currColumnX = Integer.MIN_VALUE;
        private int lastPx = Integer.MIN_VALUE;
        private int lastPz = Integer.MIN_VALUE;

        public HeightColumnCache() {
            reset();
        }

        public void reset() {
            Arrays.fill(this.prevColumn, Double.NaN);
            Arrays.fill(this.currColumn, Double.NaN);
            this.prevColumnX = Integer.MIN_VALUE;
            this.currColumnX = Integer.MIN_VALUE;
            this.lastPx = Integer.MIN_VALUE;
            this.lastPz = Integer.MIN_VALUE;
        }

        public boolean hasConsecutiveNorth(int px, int pz) {
            return this.lastPx == px && this.lastPz == pz - 1;
        }

        public double getCachedWestHeight(int px, int pz) {
            advanceColumnIfNeeded(px);
            int slot = pz - MIN_PZ;
            if (this.prevColumnX != px - 1 || slot < 0 || slot >= COLUMN_SLOTS) {
                return Double.NaN;
            }
            return this.prevColumn[slot];
        }

        public void recordHeight(int px, int pz, double height) {
            advanceColumnIfNeeded(px);
            int slot = pz - MIN_PZ;
            if (slot >= 0 && slot < COLUMN_SLOTS) {
                this.currColumn[slot] = height;
            }
            this.lastPx = px;
            this.lastPz = pz;
        }

        private void advanceColumnIfNeeded(int px) {
            if (px == this.currColumnX) {
                return;
            }
            if (px == this.currColumnX + 1) {
                double[] recycled = this.prevColumn;
                this.prevColumn = this.currColumn;
                this.currColumn = recycled;
                this.prevColumnX = this.currColumnX;
            } else {
                this.prevColumnX = Integer.MIN_VALUE;
            }
            this.currColumnX = px;
            Arrays.fill(this.currColumn, Double.NaN);
        }
    }

    /**
     * Resolves land brightness from North ({@code z - 1}) and West ({@code x - 1}) height differences
     * with a virtual light source from the Northwest, using all 4 vanilla brightness levels:
     * <ul>
     *   <li>{@link MapColor.Brightness#HIGH}: upward step facing North or West (crisp, no 1-block checkerboard)</li>
     *   <li>{@link MapColor.Brightness#NORMAL}: flat ground or grazing diagonal</li>
     *   <li>{@link MapColor.Brightness#LOW}: moderate drop (1-2 blocks) facing South or East</li>
     *   <li>{@link MapColor.Brightness#LOWEST}: steep cliff or ravine drop (&ge; 3 blocks or steep diagonal)</li>
     * </ul>
     */
    public static MapColor.Brightness resolveLandSlopeBrightness(
            double currentHeight,
            double northHeight,
            double westHeight,
            int scaleFactor
    ) {
        double deltaNorth = Double.isNaN(northHeight) ? 0.0 : (currentHeight - northHeight);
        double deltaWest = Double.isNaN(westHeight) ? 0.0 : (currentHeight - westHeight);
        double scaleAttenuation = 5.0 / (Math.max(1, scaleFactor) + 4.0);
        double gradient = (AXIS_WEIGHT * deltaNorth + AXIS_WEIGHT * deltaWest) * scaleAttenuation;

        if (gradient >= HIGH_THRESHOLD) {
            return MapColor.Brightness.HIGH;
        }
        if (gradient <= LOWEST_THRESHOLD) {
            return MapColor.Brightness.LOWEST;
        }
        if (gradient <= LOW_THRESHOLD) {
            return MapColor.Brightness.LOW;
        }
        return MapColor.Brightness.NORMAL;
    }

    /**
     * Resolves water brightness across all 4 vanilla brightness levels based on depth,
     * keeping subtle 1-pixel checkerboard transitions at band borders.
     */
    public static MapColor.Brightness resolveWaterBrightness(int waterDepth, int px, int pz) {
        int dither = (px + pz) & 1;
        int adjusted = waterDepth + dither;
        if (adjusted <= 3) {
            return MapColor.Brightness.HIGH;
        }
        if (adjusted <= 8) {
            return MapColor.Brightness.NORMAL;
        }
        if (adjusted <= 16) {
            return MapColor.Brightness.LOW;
        }
        return MapColor.Brightness.LOWEST;
    }

    /**
     * Samples the average map-visible surface height of a map pixel cell without loading
     * or generating unloaded chunks. Returns {@link Double#NaN} if the target chunk is not loaded.
     */
    public static double sampleAverageSurfaceHeight(
            Level level,
            int worldX,
            int worldZ,
            int scaleFactor,
            BlockPos.MutableBlockPos scratchPos
    ) {
        int step = Math.max(1, scaleFactor);
        int chunkX = SectionPos.blockToSectionCoord(worldX);
        int chunkZ = SectionPos.blockToSectionCoord(worldZ);
        if (!level.hasChunk(chunkX, chunkZ)) {
            return Double.NaN;
        }
        LevelChunk chunk = level.getChunk(chunkX, chunkZ);
        if (chunk.isEmpty()) {
            return Double.NaN;
        }

        int minY = level.getMinY();
        int stride = step <= 2 ? 1 : (step <= 4 ? 2 : step / 4);
        double sum = 0.0;
        int samples = 0;

        for (int dx = 0; dx < step; dx += stride) {
            int bx = worldX + dx;
            for (int dz = 0; dz < step; dz += stride) {
                int bz = worldZ + dz;
                LevelChunk sampleChunk = chunk;
                int sChunkX = SectionPos.blockToSectionCoord(bx);
                int sChunkZ = SectionPos.blockToSectionCoord(bz);
                if (sChunkX != chunkX || sChunkZ != chunkZ) {
                    if (!level.hasChunk(sChunkX, sChunkZ)) {
                        continue;
                    }
                    sampleChunk = level.getChunk(sChunkX, sChunkZ);
                    if (sampleChunk.isEmpty()) {
                        continue;
                    }
                }

                int y = sampleChunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) + 1;
                if (y > minY) {
                    BlockState state;
                    do {
                        y--;
                        scratchPos.set(bx, y, bz);
                        state = sampleChunk.getBlockState(scratchPos);
                    } while (MapColorEnhancer.resolveScanMapColor(state, state.getMapColor(level, scratchPos)) == MapColor.NONE
                            && y > minY);
                }
                sum += y;
                samples++;
            }
        }

        return samples > 0 ? sum / samples : Double.NaN;
    }
}
