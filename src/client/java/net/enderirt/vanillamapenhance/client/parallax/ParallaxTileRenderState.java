package net.enderirt.vanillamapenhance.client.parallax;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Custom {@link GuiElementRenderState} drawing a continuous viewport mosaic (or single tile) with
 * its color texture ({@code Sampler0}) and aligned heightmap ({@code Sampler1}). Parameters are
 * written as the vertex attributes described in {@link ParallaxPipelines}.
 */
public record ParallaxTileRenderState(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        Matrix3x2f pose,
        float width,
        float height,
        float shiftU,
        float shiftV,
        int anchorY,
        int minY,
        int maxY,
        int packedColor,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds
) implements GuiElementRenderState {

    /**
     * @param shiftU texture-space horizontal shift per block of height above {@code anchorY}
     * @param shiftV texture-space vertical shift per block of height above {@code anchorY}
     */
    public static ParallaxTileRenderState create(
            RenderPipeline pipeline,
            TextureSetup textureSetup,
            Matrix3x2f pose,
            float width,
            float height,
            float shiftU,
            float shiftV,
            int anchorY,
            int minY,
            int maxY,
            float reliefShading,
            int contourStep,
            float contourOpacity
    ) {
        int relief = Math.max(0, Math.min(255, Math.round(reliefShading * 255.0f)));
        int contour = Math.max(0, Math.min(255, contourStep));
        int contourAlpha = Math.max(0, Math.min(255, Math.round(contourOpacity * 255.0f)));
        int packedColor = 0xFF000000 | (relief << 16) | (contour << 8) | contourAlpha;

        int maxW = (int) Math.ceil(width);
        int maxH = (int) Math.ceil(height);
        ScreenRectangle bounds = new ScreenRectangle(0, 0, maxW, maxH).transformMaxBounds(pose);
        return new ParallaxTileRenderState(
                pipeline,
                textureSetup,
                new Matrix3x2f(pose),
                width,
                height,
                shiftU,
                shiftV,
                anchorY,
                minY,
                maxY,
                packedColor,
                null,
                bounds
        );
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        addVertex(consumer, 0.0f, 0.0f, 0.0f, 0.0f);
        addVertex(consumer, 0.0f, this.height, 0.0f, 1.0f);
        addVertex(consumer, this.width, this.height, 1.0f, 1.0f);
        addVertex(consumer, this.width, 0.0f, 1.0f, 0.0f);
    }

    private void addVertex(VertexConsumer consumer, float x, float y, float u, float v) {
        consumer.addVertexWith2DPose(this.pose, x, y)
                .setUv(u, v)
                .setColor(this.packedColor)
                .setUv1(this.minY, this.maxY)
                .setUv2(this.anchorY, 0)
                .setUv3(this.shiftU, this.shiftV);
    }
}
