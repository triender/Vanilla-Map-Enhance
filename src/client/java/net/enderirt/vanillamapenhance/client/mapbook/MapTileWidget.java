package net.enderirt.vanillamapenhance.client.mapbook;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.NonNull;

/**
 * Renders a single scale-0 ({@code 128 x 128}) vanilla map tile on {@link MapBookScreen}
 * with viewport culling when 2.5D mosaic rendering is inactive. Uses vanilla nearest-neighbor
 * sampling while a map pixel covers at least one screen pixel, and {@code LINEAR} filtering only
 * below that to avoid shimmering.
 *
 * <p>Adapted from {@code MapTile} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License, Credit: Nettakrim / Green_Jab).
 */
public class MapTileWidget implements Renderable {
    private final MapBookScreen screen;
    private final MapId mapId;
    private final MapItemSavedData mapData;
    private final Minecraft client;
    private final MapRenderState mapRenderState = new MapRenderState();

    public MapTileWidget(MapBookScreen screen, MapId id, MapItemSavedData mapData, Minecraft client) {
        this.screen = screen;
        this.mapId = id;
        this.mapData = mapData;
        this.client = client;
        refresh(client);
    }

    public void refresh(Minecraft client) {
        client.getMapRenderer().extractRenderState(this.mapId, this.mapData, this.mapRenderState);
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (this.screen.isMosaicRenderedThisFrame()) {
            return;
        }
        if (!MapGridMath.isTileVisible(
                this.mapData.centerX,
                this.mapData.centerZ,
                this.screen.panX(),
                this.screen.panY(),
                this.screen.zoom(),
                this.screen.width,
                this.screen.height
        )) {
            return;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(this.screen.panX(), this.screen.panY());
        pose.scale(this.screen.zoom(), this.screen.zoom());
        pose.translate(
                this.mapData.centerX - MapGridMath.TILE_HALF + this.screen.width / 2.0f,
                this.mapData.centerZ - MapGridMath.TILE_HALF + this.screen.height / 2.0f
        );
        if (isMinified() && this.mapRenderState.texture != null) {
            AbstractTexture texture = this.client.getTextureManager().getTexture(this.mapRenderState.texture);
            GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            graphics.blit(
                    texture.getTextureView(),
                    linearSampler,
                    0,
                    0,
                    MapGridMath.TILE_SIZE,
                    MapGridMath.TILE_SIZE,
                    0.0f,
                    1.0f,
                    0.0f,
                    1.0f
            );
        } else {
            graphics.map(this.mapRenderState);
        }
        pose.popMatrix();
    }

    /**
     * Whether one map pixel is smaller than one framebuffer pixel. The screen zoom is in GUI units,
     * which are {@code guiScale} framebuffer pixels wide, so GUI zoom alone is not enough: at zoom 0.74
     * and GUI scale 3, each map pixel still spans about 2.2 real pixels and must stay sharp.
     */
    private boolean isMinified() {
        return this.screen.framebufferPixelsPerMapPixel() < 1.0f;
    }
}
