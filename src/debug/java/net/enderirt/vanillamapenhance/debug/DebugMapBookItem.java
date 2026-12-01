package net.enderirt.vanillamapenhance.debug;

import net.enderirt.vanillamapenhance.map.MapColorConfig;
import net.enderirt.vanillamapenhance.map.MapColorEnhancer;
import net.enderirt.vanillamapenhance.map.MapRenderMode;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Debug-only scale-0 map book variant bound to a specific {@link MapRenderMode} and, optionally,
 * a bundled color profile ({@code vanilla_map_enhance/map_colors/<name>.json}) used instead of the
 * player's active palette. Like the main book it maps the area around the player while in the
 * inventory, so carrying several books side by side records the same area in each palette.
 */
public class DebugMapBookItem extends MapBookItem {
    private final MapRenderMode renderMode;
    private final @Nullable String colorProfile;
    private final String emptyNameKey;
    private final String modeTooltipKey;
    private final ChatFormatting modeColor;

    public DebugMapBookItem(
            Properties properties,
            MapRenderMode renderMode,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        this(properties, renderMode, null, emptyNameKey, modeTooltipKey, modeColor);
    }

    public DebugMapBookItem(
            Properties properties,
            MapRenderMode renderMode,
            @Nullable String colorProfile,
            String emptyNameKey,
            String modeTooltipKey,
            ChatFormatting modeColor
    ) {
        super(properties);
        this.renderMode = renderMode;
        this.colorProfile = colorProfile;
        this.emptyNameKey = emptyNameKey;
        this.modeTooltipKey = modeTooltipKey;
        this.modeColor = modeColor;
    }

    @Override
    protected MapRenderMode getRenderMode() {
        return this.renderMode;
    }

    @Override
    protected void runMapUpdate(Runnable updateAction) {
        MapColorEnhancer.runWithRules(
                this.colorProfile != null ? MapColorConfig.bundled(this.colorProfile) : null,
                () -> super.runMapUpdate(updateAction)
        );
    }

    @Override
    protected String getEmptyNameKey() {
        return this.emptyNameKey;
    }

    @Override
    public void appendHoverText(
            @NonNull ItemStack stack,
            Item.@NonNull TooltipContext context,
            @NonNull TooltipDisplay displayComponent,
            @NonNull Consumer<Component> textConsumer,
            @NonNull TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, displayComponent, textConsumer, flag);
        textConsumer.accept(Component.translatable(this.modeTooltipKey).withStyle(this.modeColor));
        textConsumer.accept(Component.translatable("item.vanilla_map_enhance_debug.compare_hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
