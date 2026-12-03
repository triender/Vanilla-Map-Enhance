package net.enderirt.vanillamapenhance.client.mapbook;

import net.enderirt.vanillamapenhance.client.parallax.MapClientSettings;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.NonNull;

import java.util.Locale;

/**
 * Compact two-column settings screen for map rendering mode, topographic contour lines, and
 * 2.5D parallax controls. Dependent controls disable automatically when their parent toggle is off.
 */
public class MapSettingsScreen extends Screen {
    private static final int BACKDROP_COLOR = 0xE810141A;
    private static final int PANEL_COLOR = 0xCC181C22;
    private static final int DIVIDER_COLOR = 0x443B4657;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int SECTION_COLOR = 0xFF9FB4CC;
    private static final int HINT_COLOR = 0xFFA8B3C2;

    private static final int ROW_HEIGHT = 20;
    private static final int ROW_GAP = 4;
    private static final int COL_GAP = 14;
    private static final int RIGHT_ROWS = 7;
    private static final int TITLE_TO_HEADER = 24;
    private static final int HEADER_TO_ROWS = 14;
    private static final int FOOTER_GAP = 10;
    private static final int PANEL_BOTTOM_PAD = 10;
    private static final int PANEL_HEIGHT =
            TITLE_TO_HEADER
                    + HEADER_TO_ROWS
                    + RIGHT_ROWS * ROW_HEIGHT
                    + (RIGHT_ROWS - 1) * ROW_GAP
                    + FOOTER_GAP
                    + ROW_HEIGHT
                    + PANEL_BOTTOM_PAD;

    private final Screen parent;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int leftColX;
    private int rightColX;
    private int colWidth;
    private int headerY;

    private Button renderModeButton;
    private Button contourButton;
    private AbstractSliderButton contourOpacitySlider;
    private Button showCoordsButton;
    private Button parallaxToggleButton;

    private Button styleButton;
    private Button viewModeButton;
    private Button invertButton;
    private AbstractSliderButton depthSlider;
    private Button qualityButton;
    private AbstractSliderButton shadingSlider;
    private Button refHeightButton;

    public MapSettingsScreen(Screen parent) {
        super(Component.translatable("gui.vanilla_map_enhance.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        MapClientSettings settings = MapClientSettings.INSTANCE;

        this.colWidth = Math.min(196, Math.max(146, (this.width - 40 - COL_GAP) / 2));
        int contentWidth = this.colWidth * 2 + COL_GAP;
        this.panelWidth = contentWidth + 24;
        this.panelLeft = (this.width - this.panelWidth) / 2;
        this.panelTop = Math.max(6, (this.height - PANEL_HEIGHT) / 2);
        this.leftColX = this.panelLeft + 12;
        this.rightColX = this.leftColX + this.colWidth + COL_GAP;
        this.headerY = this.panelTop + TITLE_TO_HEADER;

        int rowsTop = this.headerY + HEADER_TO_ROWS;
        int step = ROW_HEIGHT + ROW_GAP;

        // ---------------------------------------------------------------- Left column: Map & Contours
        int ly = rowsTop;
        this.renderModeButton = addWithTooltip(
                Button.builder(renderModeLabel(), button -> {
                            boolean nextEnhanced = settings.serverRenderMode() != MapRenderMode.ENHANCED;
                            settings.updateServerRenderMode(nextEnhanced, settings.canEditServerRenderMode());
                            ClientPlayNetworking.send(new MapBookNetwork.SetRenderModePayload(nextEnhanced));
                            button.setMessage(renderModeLabel());
                        })
                        .bounds(this.leftColX, ly, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.render_mode.tooltip"
        );

        // Leave room for the permission hint under Render Mode when the user cannot edit it
        ly += step + 12;

        this.contourButton = addWithTooltip(
                Button.builder(contourLabel(), button -> {
                            settings.setContourInterval(settings.contourInterval().next());
                            settings.save();
                            button.setMessage(contourLabel());
                            updateWidgetStates();
                        })
                        .bounds(this.leftColX, ly, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.contour.tooltip"
        );

        ly += step;

        double contourNorm = (settings.contourOpacity() - MapClientSettings.MIN_CONTOUR_OPACITY)
                / (MapClientSettings.MAX_CONTOUR_OPACITY - MapClientSettings.MIN_CONTOUR_OPACITY);
        this.contourOpacitySlider = addWithTooltip(
                new AbstractSliderButton(
                        this.leftColX,
                        ly,
                        this.colWidth,
                        ROW_HEIGHT,
                        Component.empty(),
                        Mth.clamp(contourNorm, 0.0, 1.0)
                ) {
                    {
                        updateMessage();
                    }

                    @Override
                    protected void updateMessage() {
                        int percent = Math.round(contourOpacityFromSlider(this.value) * 100.0f);
                        setMessage(Component.translatable("gui.vanilla_map_enhance.settings.contour_opacity", percent));
                    }

                    @Override
                    protected void applyValue() {
                        settings.setContourOpacity(contourOpacityFromSlider(this.value));
                        settings.save();
                    }
                },
                "gui.vanilla_map_enhance.settings.contour_opacity.tooltip"
        );

        ly += step + 8;

        this.showCoordsButton = addWithTooltip(
                Button.builder(showCoordsLabel(), button -> {
                            settings.setShowCoordinates(!settings.showCoordinates());
                            settings.save();
                            button.setMessage(showCoordsLabel());
                        })
                        .bounds(this.leftColX, ly, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.show_coords.tooltip"
        );

        ly += step;

        this.parallaxToggleButton = addWithTooltip(
                Button.builder(parallaxLabel(), button -> {
                            settings.setParallaxEnabled(!settings.isParallaxEnabled());
                            settings.save();
                            button.setMessage(parallaxLabel());
                            updateWidgetStates();
                        })
                        .bounds(this.leftColX, ly, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.parallax.tooltip"
        );

        // ---------------------------------------------------------------- Right column: 2.5D Relief
        int ry = rowsTop;
        this.styleButton = addWithTooltip(
                Button.builder(styleLabel(), button -> {
                            settings.setReliefStyle(settings.reliefStyle().next());
                            settings.save();
                            button.setMessage(styleLabel());
                        })
                        .bounds(this.rightColX, ry, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.style.tooltip"
        );

        ry += step;

        this.viewModeButton = addWithTooltip(
                Button.builder(viewModeLabel(), button -> {
                            settings.setViewMode(settings.viewMode().next());
                            settings.save();
                            button.setMessage(viewModeLabel());
                            updateWidgetStates();
                        })
                        .bounds(this.rightColX, ry, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.view.tooltip"
        );

        ry += step;

        this.invertButton = addWithTooltip(
                Button.builder(invertLabel(), button -> {
                            settings.setInvertTilt(!settings.invertTilt());
                            settings.save();
                            button.setMessage(invertLabel());
                        })
                        .bounds(this.rightColX, ry, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.invert.tooltip"
        );

        ry += step;

        double depthNorm = (settings.parallaxDepth() - MapClientSettings.MIN_DEPTH)
                / (MapClientSettings.MAX_DEPTH - MapClientSettings.MIN_DEPTH);
        this.depthSlider = addWithTooltip(
                new AbstractSliderButton(
                        this.rightColX,
                        ry,
                        this.colWidth,
                        ROW_HEIGHT,
                        Component.empty(),
                        Mth.clamp(depthNorm, 0.0, 1.0)
                ) {
                    {
                        updateMessage();
                    }

                    @Override
                    protected void updateMessage() {
                        setMessage(Component.translatable(
                                "gui.vanilla_map_enhance.settings.depth",
                                String.format(Locale.ROOT, "%.2f", depthFromSlider(this.value))
                        ));
                    }

                    @Override
                    protected void applyValue() {
                        settings.setParallaxDepth(depthFromSlider(this.value));
                        settings.save();
                    }
                },
                "gui.vanilla_map_enhance.settings.depth.tooltip"
        );

        ry += step;

        this.qualityButton = addWithTooltip(
                Button.builder(qualityLabel(), button -> {
                            settings.setPomQuality(settings.pomQuality().next());
                            settings.save();
                            button.setMessage(qualityLabel());
                        })
                        .bounds(this.rightColX, ry, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.quality.tooltip"
        );

        ry += step;

        this.shadingSlider = addWithTooltip(
                new AbstractSliderButton(
                        this.rightColX,
                        ry,
                        this.colWidth,
                        ROW_HEIGHT,
                        Component.empty(),
                        settings.reliefShading()
                ) {
                    {
                        updateMessage();
                    }

                    @Override
                    protected void updateMessage() {
                        int percent = Math.round((float) (this.value * 100.0));
                        setMessage(Component.translatable("gui.vanilla_map_enhance.settings.shading", percent));
                    }

                    @Override
                    protected void applyValue() {
                        settings.setReliefShading((float) this.value);
                        settings.save();
                    }
                },
                "gui.vanilla_map_enhance.settings.shading.tooltip"
        );

        ry += step;

        this.refHeightButton = addWithTooltip(
                Button.builder(refHeightLabel(), button -> {
                            settings.setRefHeightMode(settings.refHeightMode().next());
                            settings.save();
                            button.setMessage(refHeightLabel());
                        })
                        .bounds(this.rightColX, ry, this.colWidth, ROW_HEIGHT)
                        .build(),
                "gui.vanilla_map_enhance.settings.ref.tooltip"
        );

        // ---------------------------------------------------------------- Footer: Reset / Done
        int footerY = rowsTop + RIGHT_ROWS * ROW_HEIGHT + (RIGHT_ROWS - 1) * ROW_GAP + FOOTER_GAP;
        int footerButtonWidth = Math.min(120, this.colWidth);
        int footerGap = 12;
        int footerLeft = (this.width - (footerButtonWidth * 2 + footerGap)) / 2;

        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.settings.reset"), button -> {
                            settings.resetClientDefaults();
                            settings.save();
                            rebuildWidgets();
                        })
                        .bounds(footerLeft, footerY, footerButtonWidth, ROW_HEIGHT)
                        .build()
        );
        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.settings.done"), button -> onClose())
                        .bounds(footerLeft + footerButtonWidth + footerGap, footerY, footerButtonWidth, ROW_HEIGHT)
                        .build()
        );

        updateWidgetStates();
    }

    private <T extends AbstractWidget> T addWithTooltip(T widget, String tooltipKey) {
        widget.setTooltip(Tooltip.create(Component.translatable(tooltipKey)));
        return addRenderableWidget(widget);
    }

    private void updateWidgetStates() {
        MapClientSettings settings = MapClientSettings.INSTANCE;
        boolean parallaxOn = settings.isParallaxEnabled();
        boolean contourOn = settings.contourInterval() != MapClientSettings.ContourInterval.OFF;

        if (this.renderModeButton != null) {
            this.renderModeButton.active = settings.canEditServerRenderMode();
            this.renderModeButton.setMessage(renderModeLabel());
        }
        if (this.contourOpacitySlider != null) {
            this.contourOpacitySlider.active = contourOn;
        }
        if (this.styleButton != null) {
            this.styleButton.active = parallaxOn;
        }
        if (this.viewModeButton != null) {
            this.viewModeButton.active = parallaxOn;
        }
        if (this.invertButton != null) {
            this.invertButton.active = parallaxOn && settings.viewMode() == MapClientSettings.ViewMode.MOUSE;
        }
        if (this.depthSlider != null) {
            this.depthSlider.active = parallaxOn;
        }
        if (this.qualityButton != null) {
            this.qualityButton.active = parallaxOn;
        }
        if (this.shadingSlider != null) {
            this.shadingSlider.active = parallaxOn;
        }
        if (this.refHeightButton != null) {
            this.refHeightButton.active = parallaxOn;
        }
    }

    private static float depthFromSlider(double value) {
        return Mth.lerp((float) value, MapClientSettings.MIN_DEPTH, MapClientSettings.MAX_DEPTH);
    }

    private static float contourOpacityFromSlider(double value) {
        return Mth.lerp((float) value, MapClientSettings.MIN_CONTOUR_OPACITY, MapClientSettings.MAX_CONTOUR_OPACITY);
    }

    private Component renderModeLabel() {
        Component modeName = Component.translatable(
                MapClientSettings.INSTANCE.serverRenderMode() == MapRenderMode.ENHANCED
                        ? "gui.vanilla_map_enhance.settings.render_mode.enhanced"
                        : "gui.vanilla_map_enhance.settings.render_mode.vanilla"
        );
        return Component.translatable("gui.vanilla_map_enhance.settings.render_mode", modeName);
    }

    private Component contourLabel() {
        MapClientSettings.ContourInterval interval = MapClientSettings.INSTANCE.contourInterval();
        Component value = interval == MapClientSettings.ContourInterval.OFF
                ? Component.translatable(interval.translationKey)
                : Component.translatable(interval.translationKey, interval.blocks);
        return Component.translatable("gui.vanilla_map_enhance.settings.contour", value);
    }

    private Component showCoordsLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.show_coords",
                CommonComponents.optionStatus(MapClientSettings.INSTANCE.showCoordinates())
        );
    }

    private Component parallaxLabel() {
        return Component.translatable(
                MapClientSettings.INSTANCE.isParallaxEnabled()
                        ? "gui.vanilla_map_enhance.parallax_on"
                        : "gui.vanilla_map_enhance.parallax_off"
        );
    }

    private Component viewModeLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.view",
                Component.translatable(MapClientSettings.INSTANCE.viewMode().translationKey)
        );
    }

    private Component invertLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.invert",
                CommonComponents.optionStatus(MapClientSettings.INSTANCE.invertTilt())
        );
    }

    private Component styleLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.style",
                Component.translatable(MapClientSettings.INSTANCE.reliefStyle().translationKey)
        );
    }

    private Component qualityLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.quality",
                Component.translatable(MapClientSettings.INSTANCE.pomQuality().translationKey)
        );
    }

    private Component refHeightLabel() {
        return Component.translatable(
                "gui.vanilla_map_enhance.settings.ref",
                Component.translatable(MapClientSettings.INSTANCE.refHeightMode().translationKey)
        );
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        updateWidgetStates();

        graphics.fill(0, 0, this.width, this.height, BACKDROP_COLOR);
        graphics.fill(
                this.panelLeft,
                this.panelTop,
                this.panelLeft + this.panelWidth,
                this.panelTop + PANEL_HEIGHT,
                PANEL_COLOR
        );

        int dividerX = this.leftColX + this.colWidth + COL_GAP / 2;
        int dividerBottom = this.panelTop + PANEL_HEIGHT - ROW_HEIGHT - FOOTER_GAP - PANEL_BOTTOM_PAD;
        graphics.fill(dividerX, this.headerY, dividerX + 1, dividerBottom, DIVIDER_COLOR);

        graphics.centeredText(this.font, this.title, this.width / 2, this.panelTop + 8, TITLE_COLOR);
        graphics.centeredText(
                this.font,
                Component.translatable("gui.vanilla_map_enhance.settings.section.map"),
                this.leftColX + this.colWidth / 2,
                this.headerY,
                SECTION_COLOR
        );
        graphics.centeredText(
                this.font,
                Component.translatable("gui.vanilla_map_enhance.settings.section.parallax"),
                this.rightColX + this.colWidth / 2,
                this.headerY,
                SECTION_COLOR
        );

        if (!MapClientSettings.INSTANCE.canEditServerRenderMode() && this.renderModeButton != null) {
            graphics.centeredText(
                    this.font,
                    Component.translatable("gui.vanilla_map_enhance.settings.render_mode.no_permission"),
                    this.leftColX + this.colWidth / 2,
                    this.renderModeButton.getY() + ROW_HEIGHT + 2,
                    HINT_COLOR
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        MapClientSettings.INSTANCE.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
