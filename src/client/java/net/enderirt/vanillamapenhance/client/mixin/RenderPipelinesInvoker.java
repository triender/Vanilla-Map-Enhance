package net.enderirt.vanillamapenhance.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@link RenderPipelines#register(RenderPipeline)} for registering the 2.5D parallax pipeline.
 */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesInvoker {
    @Invoker("register")
    static RenderPipeline vme$register(RenderPipeline pipeline) {
        throw new AssertionError();
    }
}
