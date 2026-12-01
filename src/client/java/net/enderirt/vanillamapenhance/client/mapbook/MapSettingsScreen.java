package net.enderirt.vanillamapenhance.client.mapbook;

import net.enderirt.vanillamapenhance.client.parallax.MapClientSettings;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.network.MapBookNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.NonNull;

import java.util.Locale;

/**
 * Settings screen for configuring map render mode ({@code Vanilla Enhance} vs {@code Pure Vanilla})
 * and client-side 2.5D parallax parameters.
 */
public class MapSettingsScreen extends Screen {
    private static final int BACKDROP_COLOR = 0xE810141A;
    private static final int PANEL_COLOR = 0xCC181C22;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int HINT_COLOR = 0xFFA8B3C2;

    private static final int ROW_WIDTH = 220;
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_GAP = 4;
    /** Rows between the render mode row and the reset/done row. */
    private static final int PARALLAX_ROWS = 8;
    /** Extra space after the render mode row (its permission hint) and before the reset/done row. */
    private static final int SECTION_GAP = 10;
    private static final int CONTENT_HEIGHT =
            (PARALLAX_ROWS + 2) * ROW_HEIGHT + PARALLAX_ROWS * ROW_GAP + ROW_GAP + 2 * SECTION_GAP;

    private final Screen parent;
    private Button renderModeButton;

    public MapSettingsScreen(Screen parent) {
        super(Component.translatable("gui.vanilla_map_enhance.settings.title"));
        this.parent = parent;
    }

    private int contentTop() {
        return Math.max(30, (this.height - CONTENT_HEIGHT) / 2);
    }

    @Override
    protected void init() {
        MapClientSettings settings = MapClientSettings.INSTANCE;
        int x = (this.width - ROW_WIDTH) / 2;
        int y = contentTop();
        int step = ROW_HEIGHT + ROW_GAP;

        this.renderModeButton = Button.builder(renderModeLabel(), button -> {
                    boolean nextEnhanced = settings.serverRenderMode() != MapRenderMode.ENHANCED;
                    settings.updateServerRenderMode(nextEnhanced, settings.canEditServerRenderMode());
                    ClientPlayNetworking.send(new MapBookNetwork.SetRenderModePayload(nextEnhanced));
                    button.setMessage(renderModeLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build();
        this.renderModeButton.active = settings.canEditServerRenderMode();
        addRenderableWidget(this.renderModeButton);

        y += step + SECTION_GAP;

        addRenderableWidget(Button.builder(parallaxLabel(), button -> {
                    settings.setParallaxEnabled(!settings.isParallaxEnabled());
                    settings.save();
                    button.setMessage(parallaxLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step;

        double depthNorm = (settings.parallaxDepth() - MapClientSettings.MIN_DEPTH)
                / (MapClientSettings.MAX_DEPTH - MapClientSettings.MIN_DEPTH);
        addRenderableWidget(new AbstractSliderButton(x, y, ROW_WIDTH, ROW_HEIGHT, Component.empty(), Mth.clamp(depthNorm, 0.0, 1.0)) {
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
        });

        y += step;

        addRenderableWidget(Button.builder(viewModeLabel(), button -> {
                    settings.setViewMode(settings.viewMode().next());
                    settings.save();
                    button.setMessage(viewModeLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step;

        addRenderableWidget(Button.builder(invertLabel(), button -> {
                    settings.setInvertTilt(!settings.invertTilt());
                    settings.save();
                    button.setMessage(invertLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step;

        addRenderableWidget(Button.builder(styleLabel(), button -> {
                    settings.setReliefStyle(settings.reliefStyle().next());
                    settings.save();
                    button.setMessage(styleLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step;

        addRenderableWidget(Button.builder(qualityLabel(), button -> {
                    settings.setPomQuality(settings.pomQuality().next());
                    settings.save();
                    button.setMessage(qualityLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step;

        addRenderableWidget(new AbstractSliderButton(x, y, ROW_WIDTH, ROW_HEIGHT, Component.empty(), settings.reliefShading()) {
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
        });

        y += step;

        addRenderableWidget(Button.builder(refHeightLabel(), button -> {
                    settings.setRefHeightMode(settings.refHeightMode().next());
                    settings.save();
                    button.setMessage(refHeightLabel());
                })
                .bounds(x, y, ROW_WIDTH, ROW_HEIGHT)
                .build());

        y += step + SECTION_GAP;

        int halfWidth = (ROW_WIDTH - ROW_GAP) / 2;
        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.settings.reset"), button -> {
                            settings.resetClientDefaults();
                            settings.save();
                            rebuildWidgets();
                        })
                        .bounds(x, y, halfWidth, ROW_HEIGHT)
                        .build()
        );
        addRenderableWidget(
                Button.builder(Component.translatable("gui.vanilla_map_enhance.settings.done"), button -> onClose())
                        .bounds(x + halfWidth + ROW_GAP, y, halfWidth, ROW_HEIGHT)
                        .build()
        );
    }

    private static float depthFromSlider(double value) {
        return Mth.lerp((float) value, MapClientSettings.MIN_DEPTH, MapClientSettings.MAX_DEPTH);
    }

    private Component renderModeLabel() {
        Component modeName = Component.translatable(
                MapClientSettings.INSTANCE.serverRenderMode() == MapRenderMode.ENHANCED
                        ? "gui.vanilla_map_enhance.settings.render_mode.enhanced"
                        : "gui.vanilla_map_enhance.settings.render_mode.vanilla"
        );
        return Component.translatable("gui.vanilla_map_enhance.settings.render_mode", modeName);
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
        if (this.renderModeButton != null) {
            this.renderModeButton.active = MapClientSettings.INSTANCE.canEditServerRenderMode();
            this.renderModeButton.setMessage(renderModeLabel());
        }

        graphics.fill(0, 0, this.width, this.height, BACKDROP_COLOR);

        int panelW = ROW_WIDTH + 28;
        int panelX = (this.width - panelW) / 2;
        int panelTop = Math.max(8, contentTop() - 26);
        int panelBottom = contentTop() + CONTENT_HEIGHT + 10;
        graphics.fill(panelX, panelTop, panelX + panelW, panelBottom, PANEL_COLOR);

        graphics.centeredText(this.font, this.title, this.width / 2, panelTop + 8, TITLE_COLOR);

        if (!MapClientSettings.INSTANCE.canEditServerRenderMode() && this.renderModeButton != null) {
            graphics.centeredText(
                    this.font,
                    Component.translatable("gui.vanilla_map_enhance.settings.render_mode.no_permission"),
                    this.width / 2,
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
