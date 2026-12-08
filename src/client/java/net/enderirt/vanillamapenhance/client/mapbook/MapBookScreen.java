package net.enderirt.vanillamapenhance.client.mapbook;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.enderirt.vanillamapenhance.client.parallax.HeightSyncClient;
import net.enderirt.vanillamapenhance.client.parallax.MapClientSettings;
import net.enderirt.vanillamapenhance.client.parallax.ParallaxMosaicRenderer;
import net.enderirt.vanillamapenhance.client.parallax.TileHeightmapCache;
import net.enderirt.vanillamapenhance.height.MapHeightCodec;
import net.enderirt.vanillamapenhance.mapbook.MapBookState;
import net.enderirt.vanillamapenhance.mapbook.MapBookStateManager;
import net.enderirt.vanillamapenhance.mapbook.MapBookTiles;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.SectionPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Simplified zoomable world map screen displaying scale-0 tiles in a map book.
 *
 * <p>Pan/zoom screen architecture adapted from {@code MapBookScreen} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License, Credit: Nettakrim / Green_Jab),
 * simplified to scale-0 tiles with dark map backdrop, compass indicator, zoom readout,
 * center-on-player button, and direct vanilla {@link AtlasIds#MAP_DECORATIONS} sprite rendering.
 */
public class MapBookScreen extends Screen {
    protected static final int LABEL_BG_COLOR = 0xB4181C22;
    protected static final int LABEL_TEXT_COLOR = 0xFFE6ECF5;
    private static final int BACKDROP_COLOR = 0xE810141A;
    private static final int COMPASS_NORTH_COLOR = 0xFFFF6B6B;

    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_BOTTOM_MARGIN = 30;
    private static final int BUTTON_WIDTH = 80;
    private static final int BUTTON_GAP = 8;
    private static final int STATUS_BOTTOM_MARGIN = 46;
    /** On-screen size of map decoration icons, in GUI pixels. */
    private static final float ICON_SIZE = 14.0f;
    /** Decorations slightly outside the screen are still drawn so their labels do not pop in. */
    private static final float ICON_CULL_MARGIN = 24.0f;
    /** Fraction of the target zoom below which the zoom animation snaps to the target. */
    private static final float ZOOM_SNAP_EPSILON = 0.002f;
    /** Tilt of the fixed oblique view: a viewer to the south, terrain leaning north. */
    private static final float FIXED_TILT_Y = -0.85f;
    /** Tilt smoothing rate per game tick (50 ms): about 80 ms to cover 63% of a change. */
    private static final float TILT_RESPONSE_PER_TICK = 0.6f;
    /** Below this many framebuffer pixels per map pixel, parallax shifts are sub-pixel and skipped. */
    private static final float MIN_PARALLAX_PIXEL_SCALE = 0.5f;
    private static final int HEIGHT_REQUEST_INTERVAL_TICKS = 20;

    protected final int bookId;
    private float panX = 0.0f;
    private float panY = 0.0f;
    private float zoom = 1.0f;
    private float targetZoom = 1.0f;
    private float tiltX = 0.0f;
    private float tiltY = 0.0f;
    private long lastTiltNanos = -1L;
    /** Surface Y that stays still when the view tilts, in blocks. */
    private int anchorY = 63;
    private boolean panning;
    private int heightRequestTicks;
    private final ParallaxMosaicRenderer mosaicRenderer = new ParallaxMosaicRenderer();
    private boolean mosaicRenderedThisFrame;
    protected List<MapTileEntry> dimensionTiles = List.of();
    private final Map<MapId, MapTileWidget> tileWidgets = new LinkedHashMap<>();

    public MapBookScreen(int bookId) {
        super(Component.translatable("item.vanilla_map_enhance.map_book"));
        this.bookId = bookId;
    }

    @Override
    protected void init() {
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        if (this.minecraft.player != null) {
            int chunkRadius = Math.min(10, this.minecraft.options.renderDistance().get());
            TileHeightmapCache.INSTANCE.captureAroundPlayer(
                    this.minecraft.level,
                    SectionPos.blockToSectionCoord(this.minecraft.player.getBlockX()),
                    SectionPos.blockToSectionCoord(this.minecraft.player.getBlockZ()),
                    chunkRadius
            );
        }
        centerOnPlayer();
        this.tileWidgets.clear();
        refreshTileWidgets();
        this.heightRequestTicks = 0;

        int buttonY = this.height - BUTTON_BOTTOM_MARGIN;
        int step = BUTTON_WIDTH + BUTTON_GAP;
        int rowLeft = (this.width - 4 * BUTTON_WIDTH - 3 * BUTTON_GAP) / 2;

        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.settings"), button -> {
                            if (this.minecraft != null) {
                                this.minecraft.gui.setScreen(new MapSettingsScreen(this));
                            }
                        })
                        .bounds(rowLeft, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                        .build()
        );
        addRenderableWidget(
                Button.builder(parallaxButtonLabel(), button -> {
                            MapClientSettings settings = MapClientSettings.INSTANCE;
                            settings.setParallaxEnabled(!settings.isParallaxEnabled());
                            settings.save();
                            button.setMessage(parallaxButtonLabel());
                        })
                        .bounds(rowLeft + step, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                        .build()
        );
        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.center"), button -> centerOnPlayer())
                        .bounds(rowLeft + 2 * step, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                        .build()
        );
        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.close"), button -> this.onClose())
                        .bounds(rowLeft + 3 * step, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT)
                        .build()
        );
    }

    private Component parallaxButtonLabel() {
        return Component.translatable(
                MapClientSettings.INSTANCE.isParallaxEnabled()
                        ? "gui.vanilla_map_enhance.parallax_on"
                        : "gui.vanilla_map_enhance.parallax_off"
        );
    }

    @Override
    public void removed() {
        this.mosaicRenderer.close();
        this.tileWidgets.clear();
        super.removed();
    }

    protected void refreshTileWidgets() {
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        MapBookState state = MapBookStateManager.INSTANCE.getClientState(this.bookId);
        this.dimensionTiles = MapBookTiles.inDimension(state, this.minecraft.level);
        this.mosaicRenderer.markColorsDirty();
        for (MapTileWidget widget : this.tileWidgets.values()) {
            widget.refresh(this.minecraft);
        }
        for (MapTileEntry entry : this.dimensionTiles) {
            if (!this.tileWidgets.containsKey(entry.id())) {
                MapTileWidget widget = new MapTileWidget(this, entry.id(), entry.data(), this.minecraft);
                // 26.4 removed addRenderableOnly; tiles are drawn in extractRenderState, under the buttons
                this.tileWidgets.put(entry.id(), widget);
            }
        }
    }

    private void centerOnPlayer() {
        if (this.minecraft != null && this.minecraft.player != null) {
            float keepZoom = this.zoom;
            this.zoom = 1.0f;
            this.panX = (float) -this.minecraft.player.getX();
            this.panY = (float) -this.minecraft.player.getZ();
            setZoom(keepZoom, this.width / 2.0f, this.height / 2.0f);
            this.targetZoom = this.zoom;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        int tick = this.heightRequestTicks++;
        if (tick % 10 == 0) {
            this.mosaicRenderer.markColorsDirty();
        }
        if (tick % HEIGHT_REQUEST_INTERVAL_TICKS != 0 || !needsHeightMosaic()) {
            return;
        }
        HeightSyncClient.request(this.bookId, this.minecraft.level, visibleTilesByDistance());
    }

    /** Tiles on screen, closest to the screen center first. */
    private List<MapTileEntry> visibleTilesByDistance() {
        List<MapTileEntry> visible = new ArrayList<>();
        for (MapTileEntry entry : this.dimensionTiles) {
            if (MapGridMath.isTileVisible(
                    entry.data().centerX,
                    entry.data().centerZ,
                    this.panX,
                    this.panY,
                    this.zoom,
                    this.width,
                    this.height
            )) {
                visible.add(entry);
            }
        }
        float centerWorldX = screenToWorldX(this.width / 2.0);
        float centerWorldZ = screenToWorldZ(this.height / 2.0);
        visible.sort(Comparator.comparingDouble(entry -> {
            double dx = entry.data().centerX - centerWorldX;
            double dz = entry.data().centerZ - centerWorldZ;
            return dx * dx + dz * dz;
        }));
        return visible;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent click, double deltaX, double deltaY) {
        // 26.x reports SDL button numbers: left = 1, right = 3 (not GLFW's 0 and 1)
        if (click.button() == InputConstants.MOUSE_BUTTON_LEFT || click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            this.panX += (float) deltaX;
            this.panY += (float) deltaY;
            this.panning = true;
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent click) {
        this.panning = false;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0.0) {
            this.targetZoom = MapGridMath.zoomStep(this.targetZoom, (float) -verticalAmount);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float delta = graphics.partialTicks();
        if (this.zoom != this.targetZoom) {
            float nextZoom;
            if (Math.abs(this.zoom - this.targetZoom) <= this.targetZoom * ZOOM_SNAP_EPSILON) {
                nextZoom = this.targetZoom;
            } else {
                float lerpFactor = 1.0f - (float) Math.exp(-2.0 * Math.max(0.0f, delta));
                lerpFactor = Math.clamp(lerpFactor, 0.2f, 1.0f);
                nextZoom = Mth.lerp(lerpFactor, this.zoom, this.targetZoom);
            }
            setZoom(nextZoom, mouseX, mouseY);
        }

        updateTilt(mouseX, mouseY);
        this.anchorY = computeAnchorY();

        // Solid dark backdrop separates explored tiles from the live world behind
        graphics.fill(0, 0, this.width, this.height, BACKDROP_COLOR);

        boolean parallaxActive = isParallaxActive();
        this.mosaicRenderedThisFrame = needsHeightMosaic()
                && this.minecraft != null
                && this.minecraft.level != null
                && this.mosaicRenderer.render(
                        graphics,
                        this.minecraft.level.dimension(),
                        this.dimensionTiles,
                        this.panX,
                        this.panY,
                        this.zoom,
                        this.width,
                        this.height,
                        parallaxActive,
                        this.tiltX,
                        this.tiltY,
                        this.anchorY,
                        framebufferPixelsPerMapPixel() < 1.0f
                );

        for (MapTileWidget widget : this.tileWidgets.values()) {
            widget.extractRenderState(graphics);
        }

        super.extractRenderState(graphics);

        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }

        TextureAtlas decorationAtlas = this.minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.MAP_DECORATIONS);
        renderDecorations(graphics, decorationAtlas);
        renderPlayerMarker(graphics, decorationAtlas, this.minecraft.player);
        renderCompass(graphics);
        renderStatusPill(graphics, mouseX, mouseY);
    }

    private void updateTilt(int mouseX, int mouseY) {
        // Real elapsed time, in ticks: unaffected by tick rate changes and frozen game time
        long now = System.nanoTime();
        float elapsedTicks = this.lastTiltNanos < 0L ? 0.0f : (now - this.lastTiltNanos) / 50_000_000.0f;
        this.lastTiltNanos = now;

        MapClientSettings settings = MapClientSettings.INSTANCE;
        boolean mouseView = settings.viewMode() == MapClientSettings.ViewMode.MOUSE;
        if (this.panning && mouseView) {
            // Hold the view still while dragging, so the map does not lean while it slides
            return;
        }
        float targetX = 0.0f;
        float targetY = 0.0f;
        if (isParallaxActive()) {
            if (mouseView) {
                targetX = Math.clamp((mouseX - this.width * 0.5f) / Math.max(1.0f, this.width * 0.5f), -1.0f, 1.0f);
                targetY = Math.clamp((mouseY - this.height * 0.5f) / Math.max(1.0f, this.height * 0.5f), -1.0f, 1.0f);
                if (settings.invertTilt()) {
                    targetX = -targetX;
                    targetY = -targetY;
                }
            } else {
                targetY = FIXED_TILT_Y;
            }
        }
        float lerp = 1.0f - (float) Math.exp(-TILT_RESPONSE_PER_TICK * Math.clamp(elapsedTicks, 0.0f, 10.0f));
        this.tiltX = Mth.lerp(lerp, this.tiltX, targetX);
        this.tiltY = Mth.lerp(lerp, this.tiltY, targetY);
    }

    private int computeAnchorY() {
        if (this.minecraft == null || this.minecraft.level == null) {
            return 63;
        }
        if (MapClientSettings.INSTANCE.refHeightMode() == MapClientSettings.RefHeightMode.PLAYER_Y
                && this.minecraft.player != null) {
            return Mth.floor(this.minecraft.player.getY());
        }
        return this.minecraft.level.getSeaLevel();
    }

    private void renderDecorations(GuiGraphicsExtractor graphics, TextureAtlas decorationAtlas) {
        Font font = this.font;
        Matrix3x2fStack pose = graphics.pose();
        Set<String> seenDecorations = new HashSet<>();
        List<int[]> drawnLabelBoxes = new ArrayList<>();

        for (MapTileEntry entry : this.dimensionTiles) {
            for (MapDecoration decoration : entry.data().getDecorations()) {
                if (decoration.type().equals(MapDecorationTypes.PLAYER)
                        || decoration.type().equals(MapDecorationTypes.PLAYER_OFF_MAP)
                        || decoration.type().equals(MapDecorationTypes.PLAYER_OFF_LIMITS)) {
                    continue;
                }

                // Decoration coordinates span [-128, 127] across the tile: two units per block
                float worldX = entry.data().centerX - MapGridMath.TILE_HALF + (decoration.x() + MapGridMath.TILE_SIZE + 1) * 0.5f;
                float worldZ = entry.data().centerZ - MapGridMath.TILE_HALF + (decoration.y() + MapGridMath.TILE_SIZE + 1) * 0.5f;
                int blockX = Mth.floor(worldX);
                int blockZ = Mth.floor(worldZ);
                String dedupKey = decoration.getSpriteLocation() + ":" + blockX + "," + blockZ;
                if (!seenDecorations.add(dedupKey)) {
                    continue;
                }

                float heightDelta = parallaxHeightDelta(blockX, blockZ);
                float screenX = worldToScreenX(worldX) + parallaxShiftX(heightDelta);
                float screenY = worldToScreenY(worldZ) + parallaxShiftY(heightDelta);

                if (screenX < -ICON_CULL_MARGIN || screenX > this.width + ICON_CULL_MARGIN
                        || screenY < -ICON_CULL_MARGIN || screenY > this.height + ICON_CULL_MARGIN) {
                    continue;
                }

                TextureAtlasSprite sprite = decorationAtlas.getSprite(decoration.getSpriteLocation());
                pose.pushMatrix();
                pose.translate(screenX, screenY);
                pose.scale(ICON_SIZE, ICON_SIZE);
                pose.translate(-0.5f, -0.5f);
                graphics.blitSprite(GuiPipeline.TEXTURED, sprite, 0, 0, 1, 1, -1);
                pose.popMatrix();

                if (decoration.name().isPresent()) {
                    Component label = decoration.name().get();
                    int textWidth = font.width(label);
                    int lx = (int) (screenX - textWidth / 2.0f);
                    int ly = (int) (screenY + 9.0f);
                    int x0 = lx - 2;
                    int y0 = ly - 1;
                    int x1 = lx + textWidth + 2;
                    int y1 = ly + 10;
                    if (!overlapsAny(drawnLabelBoxes, x0, y0, x1, y1)) {
                        drawnLabelBoxes.add(new int[]{x0, y0, x1, y1});
                        pose.pushMatrix();
                        pose.translate(lx, ly);
                        graphics.fill(-2, -1, textWidth + 2, 10, LABEL_BG_COLOR);
                        graphics.text(font, label, 0, 0, -1, true);
                        pose.popMatrix();
                    }
                }
            }
        }
    }

    private static boolean overlapsAny(List<int[]> boxes, int x0, int y0, int x1, int y1) {
        for (int[] box : boxes) {
            if (x0 < box[2] && x1 > box[0] && y0 < box[3] && y1 > box[1]) {
                return true;
            }
        }
        return false;
    }

    private void renderPlayerMarker(GuiGraphicsExtractor graphics, TextureAtlas decorationAtlas, Player player) {
        float playerHeightDelta = (this.mosaicRenderedThisFrame && isParallaxActive())
                ? (float) player.getY() - this.anchorY
                : 0.0f;
        float screenX = worldToScreenX((float) player.getX()) + parallaxShiftX(playerHeightDelta);
        float screenY = worldToScreenY((float) player.getZ()) + parallaxShiftY(playerHeightDelta);
        TextureAtlasSprite playerSprite = decorationAtlas.getSprite(MapDecorationTypes.PLAYER.value().assetId());

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(screenX, screenY);
        pose.rotate((float) Math.toRadians(player.getYRot()) + (float) Math.PI);
        pose.scale(ICON_SIZE, ICON_SIZE);
        pose.translate(-0.5f, -0.5f);
        graphics.blitSprite(GuiPipeline.TEXTURED, playerSprite, 0, 0, 1, 1, -1);
        pose.popMatrix();
    }

    private void renderCompass(GuiGraphicsExtractor graphics) {
        int cx = this.width - 28;
        int cy = 26;
        graphics.fill(cx - 20, cy - 18, cx + 20, cy + 18, LABEL_BG_COLOR);
        graphics.centeredText(this.font, "N", cx, cy - 14, COMPASS_NORTH_COLOR);
        graphics.centeredText(this.font, "S", cx, cy + 7, LABEL_TEXT_COLOR);
        graphics.centeredText(this.font, "W", cx - 12, cy - 4, LABEL_TEXT_COLOR);
        graphics.centeredText(this.font, "E", cx + 12, cy - 4, LABEL_TEXT_COLOR);
    }

    private void renderStatusPill(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        String text;
        if (MapClientSettings.INSTANCE.showCoordinates()) {
            int worldX = Mth.floor(screenToWorldX(mouseX));
            int worldZ = Mth.floor(screenToWorldZ(mouseY));
            text = String.format(Locale.ROOT, "X: %d  Z: %d  |  %.2fx", worldX, worldZ, this.zoom);
        } else {
            text = String.format(Locale.ROOT, "%.2fx", this.zoom);
        }
        int textWidth = this.font.width(text);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((int) (this.width / 2.0f - textWidth / 2.0f), this.height - STATUS_BOTTOM_MARGIN);
        graphics.fill(-4, -2, textWidth + 4, 10, LABEL_BG_COLOR);
        graphics.text(this.font, text, 0, 0, -1, true);
        pose.popMatrix();
    }

    float panX() {
        return this.panX;
    }

    float panY() {
        return this.panY;
    }

    float zoom() {
        return this.zoom;
    }

    /**
     * Whether tiles are drawn in 2.5D: enabled in settings, not in a dimension with a ceiling (its
     * "surface" is the bedrock roof), and zoomed in enough for the shifts to be visible.
     */
    boolean isParallaxActive() {
        return MapClientSettings.INSTANCE.isParallaxEnabled() && canRenderHeightMosaic();
    }

    /** Whether topographic contour lines are active on the map. */
    boolean isContourActive() {
        return MapClientSettings.INSTANCE.contourInterval() != MapClientSettings.ContourInterval.OFF
                && canRenderHeightMosaic();
    }

    private boolean needsHeightMosaic() {
        return isParallaxActive() || isContourActive();
    }

    private boolean canRenderHeightMosaic() {
        return this.minecraft != null
                && this.minecraft.level != null
                && !this.minecraft.level.dimensionType().hasCeiling()
                && framebufferPixelsPerMapPixel() >= MIN_PARALLAX_PIXEL_SCALE;
    }

    /**
     * Framebuffer pixels covered by one map pixel. The screen zoom is in GUI units, which are
     * {@code guiScale} framebuffer pixels wide.
     */
    float framebufferPixelsPerMapPixel() {
        if (this.minecraft == null) {
            return this.zoom;
        }
        Window window = this.minecraft.getWindow();
        int guiWidth = window.getGuiScaledWidth();
        float pixelsPerGuiUnit = guiWidth > 0 ? (float) window.getWidth() / guiWidth : 1.0f;
        return this.zoom * pixelsPerGuiUnit;
    }

    boolean isMosaicRenderedThisFrame() {
        return this.mosaicRenderedThisFrame;
    }

    /** Height of the terrain at a block above the anchor plane, or 0 where it is unknown. */
    private float parallaxHeightDelta(int worldX, int worldZ) {
        if (!this.mosaicRenderedThisFrame || !isParallaxActive() || this.minecraft == null || this.minecraft.level == null) {
            return 0.0f;
        }
        short h = TileHeightmapCache.INSTANCE.getHeightAt(this.minecraft.level.dimension(), worldX, worldZ);
        if (h == MapHeightCodec.UNKNOWN) {
            return 0.0f;
        }
        return h - this.anchorY;
    }

    /** Screen shift of something {@code heightDelta} blocks above the anchor; matches the shader. */
    private float parallaxShiftX(float heightDelta) {
        return shiftPerBlockU() * MapGridMath.TILE_SIZE * this.zoom * heightDelta;
    }

    private float parallaxShiftY(float heightDelta) {
        return shiftPerBlockV() * MapGridMath.TILE_SIZE * this.zoom * heightDelta;
    }

    /** Tile texture-space horizontal shift per block of height above the anchor. */
    float shiftPerBlockU() {
        return this.tiltX * MapClientSettings.INSTANCE.parallaxDepth() / MapGridMath.TILE_SIZE;
    }

    /** Tile texture-space vertical shift per block of height above the anchor. */
    float shiftPerBlockV() {
        return this.tiltY * MapClientSettings.INSTANCE.parallaxDepth() / MapGridMath.TILE_SIZE;
    }

    int anchorY() {
        return this.anchorY;
    }

    protected float worldToScreenX(float worldX) {
        return this.panX + (worldX + this.width / 2.0f) * this.zoom;
    }

    protected float worldToScreenY(float worldZ) {
        return this.panY + (worldZ + this.height / 2.0f) * this.zoom;
    }

    protected float screenToWorldX(double screenX) {
        return (float) ((screenX - this.panX) / this.zoom - this.width / 2.0f);
    }

    protected float screenToWorldZ(double screenY) {
        return (float) ((screenY - this.panY) / this.zoom - this.height / 2.0f);
    }

    /** Changes zoom while keeping the world point under {@code (pivotX, pivotY)} fixed on screen. */
    private void setZoom(float newZoom, float pivotX, float pivotY) {
        float ratio = newZoom / this.zoom;
        this.panX = ratio * (this.panX - pivotX) + pivotX;
        this.panY = ratio * (this.panY - pivotY) + pivotY;
        this.zoom = newZoom;
    }
}
