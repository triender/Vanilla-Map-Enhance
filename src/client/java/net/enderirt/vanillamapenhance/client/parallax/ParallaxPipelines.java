package net.enderirt.vanillamapenhance.client.parallax;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;

/**
 * Registers the 2.5D parallax occlusion mapping pipelines: one per quality (Fast, Balanced, High)
 * and relief style (smooth slopes, or blocky columns built with the {@code BLOCKY} shader define).
 *
 * <p>Per-tile parameters travel as vertex attributes so the shader and the CPU-side marker
 * placement use exactly the same values (no 4-bit packing):
 * <ul>
 *   <li>{@code UV0} (float x2): tile texture coordinate.</li>
 *   <li>{@code Color} (unorm8 x4): {@code r} = relief shading strength.</li>
 *   <li>{@code UV1} (int16 x2): lowest and highest known surface Y around the tile, in blocks.</li>
 *   <li>{@code UV2} (int16 x2): anchor Y in blocks, unused.</li>
 *   <li>{@code UV3} (float x2): texture-space shift per block above the anchor.</li>
 * </ul>
 */
public final class ParallaxPipelines {
    public static final VertexFormat VERTEX_FORMAT = VertexFormat.builder(0)
            .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
            .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
            .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
            .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
            .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
            .addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
            .build();

    public static final GuiPipeline PARALLAX_FAST = register("parallax_tile_fast", 12, false);
    public static final GuiPipeline PARALLAX_BALANCED = register("parallax_tile_balanced", 24, false);
    public static final GuiPipeline PARALLAX_HIGH = register("parallax_tile_high", 40, false);
    public static final GuiPipeline BLOCKY_FAST = register("parallax_tile_blocky_fast", 12, true);
    public static final GuiPipeline BLOCKY_BALANCED = register("parallax_tile_blocky_balanced", 24, true);
    public static final GuiPipeline BLOCKY_HIGH = register("parallax_tile_blocky_high", 40, true);

    /**
     * @param pomSteps ray march steps of the smooth style; the blocky style allows 8 times as many
     *                 cell crossings
     * @param blocky   draws every map pixel as a column of whole blocks with shaded walls
     */
    private static GuiPipeline register(String name, int pomSteps, boolean blocky) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(VanillaMapEnhanceMod.id("pipeline/" + name))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexShader(VanillaMapEnhanceMod.id("core/parallax_tile"))
                .withFragmentShader(VanillaMapEnhanceMod.id("core/parallax_tile"))
                .withShaderDefine("POM_STEPS", pomSteps);
        if (blocky) {
            builder.withShaderDefine("BLOCKY");
        }
        // 26.4 has no static pipeline registry: build once and hand the GUI renderer a wrapper
        RenderPipeline pipeline = builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                        .withVertexBinding(0, VERTEX_FORMAT)
                        .withPrimitiveTopology(PrimitiveTopology.QUADS)
                        .build();
        return GuiPipeline.of(() -> pipeline);
    }

    public static GuiPipeline forSettings(MapClientSettings.PomQuality quality, MapClientSettings.ReliefStyle style) {
        boolean blocky = style == MapClientSettings.ReliefStyle.BLOCKY;
        return switch (quality) {
            case FAST -> blocky ? BLOCKY_FAST : PARALLAX_FAST;
            case BALANCED -> blocky ? BLOCKY_BALANCED : PARALLAX_BALANCED;
            case HIGH -> blocky ? BLOCKY_HIGH : PARALLAX_HIGH;
        };
    }

    private ParallaxPipelines() {
    }

    public static void init() {
    }
}
