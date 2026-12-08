package net.enderirt.vanillamapenhance.client.parallax;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.enderirt.vanillamapenhance.client.mixin.GuiGraphicsExtractorAccessor;
import net.enderirt.vanillamapenhance.height.MapHeightCodec;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Composites all currently visible scale-0 map tiles into a single continuous color texture
 * ({@link GpuFormat#RGBA8_UNORM}) and an aligned 16-bit heightmap texture ({@link GpuFormat#RG16_UNORM}),
 * then draws the entire visible map in one seamless 2.5D POM pass.
 *
 * <p>Because adjacent tiles share one continuous texture, POM rays that cross tile borders sample
 * real neighbor colors and heights instead of clamping to tile edges, eliminating edge stripes
 * at any parallax depth.
 */
public final class ParallaxMosaicRenderer implements AutoCloseable {
    public static final int MIN_Y = -64;
    public static final int MAX_Y = 320;
    public static final float HEIGHT_SPAN = (float) (MAX_Y - MIN_Y);

    /** Transparent margin around the mosaic so mountains near explored borders can lean freely. */
    private static final int MARGIN = 32;
    /** Maximum texture dimension supported by the mosaic; falls back to flat 2D beyond this. */
    private static final int MAX_TEX_DIM = 4096;
    /** Extra world-block padding around the screen when selecting tiles to include in the mosaic. */
    private static final int CULL_PADDING_BLOCKS = 64;
    /** Distance in map pixels over which confidence fades from known to unknown terrain. */
    private static final int FADE_TEXELS = 6;

    private static final class TexturePair implements AutoCloseable {
        final int width;
        final int height;
        final GpuTexture colorTex;
        final GpuTextureView colorView;
        final GpuTexture heightTex;
        final GpuTextureView heightView;

        TexturePair(int width, int height) {
            this.width = width;
            this.height = height;
            GpuDevice device = RenderSystem.getDevice();
            int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST;
            this.colorTex = device.createTexture("vme_mosaic_color", usage, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            this.colorView = device.createTextureView(this.colorTex);
            this.heightTex = device.createTexture("vme_mosaic_height", usage, GpuFormat.RG16_UNORM, width, height, 1, 1);
            this.heightView = device.createTextureView(this.heightTex);
        }

        @Override
        public void close() {
            this.colorView.close();
            this.colorTex.close();
            this.heightView.close();
            this.heightTex.close();
        }
    }

    private @Nullable TexturePair activeTextures;
    private final List<TexturePair> retiredTextures = new ArrayList<>();

    private @Nullable ResourceKey<Level> lastDimension;
    private int lastMinGridX = Integer.MIN_VALUE;
    private int lastMinGridZ = Integer.MIN_VALUE;
    private int lastCols = -1;
    private int lastRows = -1;
    private int lastHeightHash = Integer.MIN_VALUE;
    private int lastColorHash = Integer.MIN_VALUE;
    private boolean hasHeightData;
    private int minY;
    private int maxY;
    private boolean colorDirty = true;

    public static float normalizeHeight(float worldY) {
        return Math.clamp((worldY - MIN_Y) / HEIGHT_SPAN, 0.0f, 1.0f);
    }

    public void markColorsDirty() {
        this.colorDirty = true;
    }

    /**
     * Renders the visible map tiles in one continuous 2.5D POM pass.
     *
     * @return {@code true} if the mosaic was drawn; {@code false} if callers should fall back to flat 2D tiles.
     */
    public boolean render(
            GuiGraphicsExtractor graphics,
            ResourceKey<Level> dimension,
            List<MapTileEntry> dimensionTiles,
            float panX,
            float panY,
            float zoom,
            int screenWidth,
            int screenHeight,
            boolean parallaxActive,
            float tiltX,
            float tiltY,
            int anchorY,
            boolean minified
    ) {
        flushRetired();

        if (dimensionTiles.isEmpty()) {
            return false;
        }

        float invZoom = 1.0f / Math.max(zoom, 1.0e-4f);
        float minWorldX = (-panX) * invZoom - screenWidth * 0.5f - CULL_PADDING_BLOCKS;
        float maxWorldX = (screenWidth - panX) * invZoom - screenWidth * 0.5f + CULL_PADDING_BLOCKS;
        float minWorldZ = (-panY) * invZoom - screenHeight * 0.5f - CULL_PADDING_BLOCKS;
        float maxWorldZ = (screenHeight - panY) * invZoom - screenHeight * 0.5f + CULL_PADDING_BLOCKS;

        List<MapTileEntry> visible = new ArrayList<>();
        int minGx = Integer.MAX_VALUE;
        int maxGx = Integer.MIN_VALUE;
        int minGz = Integer.MAX_VALUE;
        int maxGz = Integer.MIN_VALUE;

        for (MapTileEntry entry : dimensionTiles) {
            int cx = entry.data().centerX;
            int cz = entry.data().centerZ;
            if (cx + MapGridMath.TILE_HALF < minWorldX || cx - MapGridMath.TILE_HALF > maxWorldX
                    || cz + MapGridMath.TILE_HALF < minWorldZ || cz - MapGridMath.TILE_HALF > maxWorldZ) {
                continue;
            }
            int gx = MapGridMath.toGridCoord(cx);
            int gz = MapGridMath.toGridCoord(cz);
            visible.add(entry);
            minGx = Math.min(minGx, gx);
            maxGx = Math.max(maxGx, gx);
            minGz = Math.min(minGz, gz);
            maxGz = Math.max(maxGz, gz);
        }

        if (visible.isEmpty()) {
            return false;
        }

        int cols = maxGx - minGx + 1;
        int rows = maxGz - minGz + 1;
        int mosaicW = cols * MapGridMath.TILE_SIZE + MARGIN * 2;
        int mosaicH = rows * MapGridMath.TILE_SIZE + MARGIN * 2;
        if (mosaicW > MAX_TEX_DIM || mosaicH > MAX_TEX_DIM) {
            return false;
        }

        boolean layoutChanged = !dimension.equals(this.lastDimension)
                || minGx != this.lastMinGridX
                || minGz != this.lastMinGridZ
                || cols != this.lastCols
                || rows != this.lastRows
                || this.activeTextures == null
                || this.activeTextures.width != mosaicW
                || this.activeTextures.height != mosaicH;

        int heightHash = computeHeightHash(dimension, visible);
        int colorHash = this.lastColorHash;
        boolean colorsChanged = false;
        if (layoutChanged || this.colorDirty) {
            colorHash = computeColorHash(visible);
            colorsChanged = colorHash != this.lastColorHash;
            this.colorDirty = false;
        }

        if (layoutChanged || colorsChanged || heightHash != this.lastHeightHash) {
            ensureTextures(mosaicW, mosaicH);
            uploadMosaic(this.activeTextures, dimension, visible, minGx, minGz, mosaicW, mosaicH);
            this.lastDimension = dimension;
            this.lastMinGridX = minGx;
            this.lastMinGridZ = minGz;
            this.lastCols = cols;
            this.lastRows = rows;
            this.lastHeightHash = heightHash;
            this.lastColorHash = colorHash;
        }

        if (!this.hasHeightData || this.activeTextures == null) {
            return false;
        }

        int originWorldX = MapGridMath.gridToCenter(minGx) - MapGridMath.TILE_HALF - MARGIN;
        int originWorldZ = MapGridMath.gridToCenter(minGz) - MapGridMath.TILE_HALF - MARGIN;

        MapClientSettings settings = MapClientSettings.INSTANCE;
        float depth = parallaxActive ? settings.parallaxDepth() : 0.0f;
        float shiftU = parallaxActive ? tiltX * depth / mosaicW : 0.0f;
        float shiftV = parallaxActive ? tiltY * depth / mosaicH : 0.0f;
        float reliefShading = parallaxActive ? settings.reliefShading() : 0.0f;
        var pipeline = parallaxActive
                ? ParallaxPipelines.forSettings(settings.pomQuality(), settings.reliefStyle())
                : ParallaxPipelines.PARALLAX_FAST;

        GpuSampler colorSampler = RenderSystem.getSamplerCache().getClampToEdge(
                minified ? FilterMode.LINEAR : FilterMode.NEAREST
        );
        GpuSampler heightSampler = RenderSystem.getSamplerCache().getSampler(
                AddressMode.CLAMP_TO_EDGE,
                AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR,
                FilterMode.LINEAR,
                false
        );
        TextureSetup setup = TextureSetup.doubleTexture(
                this.activeTextures.colorView,
                colorSampler,
                this.activeTextures.heightView,
                heightSampler
        );

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(panX, panY);
        pose.scale(zoom, zoom);
        pose.translate(originWorldX + screenWidth * 0.5f, originWorldZ + screenHeight * 0.5f);

        ((GuiGraphicsExtractorAccessor) graphics).vme$guiRenderState().addGuiElement(
                ParallaxTileRenderState.create(
                        pipeline,
                        setup,
                        pose,
                        mosaicW,
                        mosaicH,
                        shiftU,
                        shiftV,
                        anchorY,
                        this.minY,
                        this.maxY,
                        reliefShading,
                        settings.contourInterval().blocks,
                        settings.contourOpacity()
                )
        );
        pose.popMatrix();
        return true;
    }

    private void ensureTextures(int width, int height) {
        if (this.activeTextures != null
                && this.activeTextures.width == width
                && this.activeTextures.height == height) {
            return;
        }
        if (this.activeTextures != null) {
            this.retiredTextures.add(this.activeTextures);
        }
        this.activeTextures = new TexturePair(width, height);
    }

    private static int computeHeightHash(ResourceKey<Level> dimension, List<MapTileEntry> visible) {
        TileHeightmapCache cache = TileHeightmapCache.INSTANCE;
        int hash = visible.size();
        for (MapTileEntry entry : visible) {
            int cx = entry.data().centerX;
            int cz = entry.data().centerZ;
            hash = 31 * hash + entry.id().id();
            hash = 31 * hash + cache.getNeighborhoodRevision(dimension, cx, cz);
        }
        return hash;
    }

    private static int computeColorHash(List<MapTileEntry> visible) {
        int hash = visible.size();
        for (MapTileEntry entry : visible) {
            hash = 31 * hash + Arrays.hashCode(entry.data().colors);
        }
        return hash;
    }

    private void uploadMosaic(
            TexturePair target,
            ResourceKey<Level> dimension,
            List<MapTileEntry> visible,
            int minGx,
            int minGz,
            int width,
            int height
    ) {
        int pixelCount = width * height;
        int[] colorPixels = new int[pixelCount];
        int[] rawHeights = new int[pixelCount];
        Arrays.fill(rawHeights, MapHeightCodec.UNKNOWN);

        TileHeightmapCache cache = TileHeightmapCache.INSTANCE;
        for (MapTileEntry entry : visible) {
            int gx = MapGridMath.toGridCoord(entry.data().centerX);
            int gz = MapGridMath.toGridCoord(entry.data().centerZ);
            int dstX = (gx - minGx) * MapGridMath.TILE_SIZE + MARGIN;
            int dstZ = (gz - minGz) * MapGridMath.TILE_SIZE + MARGIN;

            byte[] colors = entry.data().colors;
            TileHeightmapCache.TileHeightData heightTile = cache.getTileByGrid(dimension, gx, gz);
            for (int lz = 0; lz < MapGridMath.TILE_SIZE; lz++) {
                int dstRow = (dstZ + lz) * width + dstX;
                int srcRow = lz * MapGridMath.TILE_SIZE;
                for (int lx = 0; lx < MapGridMath.TILE_SIZE; lx++) {
                    int packedId = colors[srcRow + lx] & 0xFF;
                    if (packedId != 0) {
                        colorPixels[dstRow + lx] = argbToAbgr(MapColor.getColorFromPackedId(packedId));
                    }
                    if (heightTile != null) {
                        rawHeights[dstRow + lx] = heightTile.heights[srcRow + lx];
                    }
                }
            }
        }

        // Bounded multi-source BFS (up to FADE_TEXELS) so explored/unexplored borders ease smoothly
        int[] dist = new int[pixelCount];
        Arrays.fill(dist, Integer.MAX_VALUE);
        int[] queue = new int[pixelCount];
        int head = 0;
        int tail = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;

        for (int i = 0; i < pixelCount; i++) {
            if (rawHeights[i] != MapHeightCodec.UNKNOWN) {
                dist[i] = 0;
                queue[tail++] = i;
                min = Math.min(min, rawHeights[i]);
                max = Math.max(max, rawHeights[i]);
            }
        }

        this.hasHeightData = tail > 0;
        this.minY = this.hasHeightData ? min : 0;
        this.maxY = this.hasHeightData ? max : 0;

        while (head < tail) {
            int idx = queue[head++];
            int nextDist = dist[idx] + 1;
            if (nextDist > FADE_TEXELS) {
                continue;
            }
            int x = idx % width;
            int z = idx / width;
            if (x > 0) {
                tail = visit(idx - 1, idx, nextDist, rawHeights, dist, queue, tail);
            }
            if (x < width - 1) {
                tail = visit(idx + 1, idx, nextDist, rawHeights, dist, queue, tail);
            }
            if (z > 0) {
                tail = visit(idx - width, idx, nextDist, rawHeights, dist, queue, tail);
            }
            if (z < height - 1) {
                tail = visit(idx + width, idx, nextDist, rawHeights, dist, queue, tail);
            }
        }

        ByteBuffer colorBuf = MemoryUtil.memAlloc(pixelCount * 4).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer heightBuf = MemoryUtil.memAlloc(pixelCount * 4).order(ByteOrder.LITTLE_ENDIAN);
        try {
            colorBuf.asIntBuffer().put(colorPixels);
            for (int i = 0; i < pixelCount; i++) {
                int d = dist[i];
                if (d == Integer.MAX_VALUE || d >= FADE_TEXELS) {
                    heightBuf.putShort((short) 0);
                    heightBuf.putShort((short) 0);
                } else {
                    float confidence = 1.0f - d / (float) FADE_TEXELS;
                    heightBuf.putShort((short) (Math.round(normalizeHeight(rawHeights[i]) * 65535.0f) & 0xFFFF));
                    heightBuf.putShort((short) (Math.round(confidence * 65535.0f) & 0xFFFF));
                }
            }
            heightBuf.flip();

            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToTexture(target.colorTex, colorBuf, 0, 0, 0, 0, width, height);
            encoder.writeToTexture(target.heightTex, heightBuf, 0, 0, 0, 0, width, height);
        } finally {
            MemoryUtil.memFree(colorBuf);
            MemoryUtil.memFree(heightBuf);
        }
    }

    private static int visit(int target, int source, int nextDist, int[] heights, int[] dist, int[] queue, int tail) {
        if (dist[target] != Integer.MAX_VALUE) {
            return tail;
        }
        dist[target] = nextDist;
        heights[target] = heights[source];
        queue[tail] = target;
        return tail + 1;
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00) | ((argb & 0x00FF0000) >>> 16) | ((argb & 0x000000FF) << 16);
    }

    private void flushRetired() {
        if (this.retiredTextures.isEmpty()) {
            return;
        }
        for (TexturePair pair : this.retiredTextures) {
            pair.close();
        }
        this.retiredTextures.clear();
    }

    @Override
    public void close() {
        flushRetired();
        if (this.activeTextures != null) {
            this.activeTextures.close();
            this.activeTextures = null;
        }
    }
}
