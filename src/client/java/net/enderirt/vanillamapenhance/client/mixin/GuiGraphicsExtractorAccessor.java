package net.enderirt.vanillamapenhance.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes {@link GuiRenderState} on {@link GuiGraphicsExtractor} so custom 2.5D map tile elements
 * can be submitted with multi-texture {@code TextureSetup}.
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {
    @Accessor("guiRenderState")
    GuiRenderState vme$guiRenderState();
}
