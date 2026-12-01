package net.enderirt.vanillamapenhance.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.enderirt.vanillamapenhance.mapbook.MapBookItem;
import net.enderirt.vanillamapenhance.mapbook.MapBookTiles;
import net.enderirt.vanillamapenhance.mapbook.MapTileEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Keeps maps and map books raised while rowing a boat, and previews the nearest scale-0 tile
 * when holding a {@link MapBookItem} in first person.
 *
 * <p>Adapted from {@code ItemInHandRendererMixin} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License, Credit: Nettakrim / Green_Jab).
 */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonHandsAndItemsMixin {
    @Shadow
    private ItemStack mainHandItem;
    @Shadow
    private float mainHandHeight;
    @Shadow
    private ItemStack offHandItem;
    @Shadow
    private float offHandHeight;

    @Unique
    private static boolean vme$isHeldMapLike(ItemStack stack) {
        return stack.has(DataComponents.MAP_ID) || stack.getItem() instanceof MapBookItem;
    }

    @ModifyVariable(method = "extractMapRenderState", at = @At("HEAD"), argsOnly = true)
    private ItemStack vme$swapMapBookForNearestTile(ItemStack itemStack) {
        if (itemStack.getItem() instanceof MapBookItem) {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null) {
                return itemStack;
            }
            MapTileEntry nearest = MapBookTiles.nearest(
                    MapBookItem.getBookState(itemStack, client.level), client.level, client.player.position());
            if (nearest == null) {
                return itemStack;
            }
            ItemStack preview = new ItemStack(Items.FILLED_MAP, 1);
            preview.set(DataComponents.MAP_ID, nearest.id());
            return preview;
        }
        return itemStack;
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 0)
    )
    private float vme$keepMainHandMapVisibleInBoat(
            float value,
            float min,
            float max,
            Operation<Float> original,
            @Local(argsOnly = true) LocalPlayer player
    ) {
        if (vme$isHeldMapLike(this.mainHandItem)) {
            float attackAnim = player.getItemSwapScale(1.0F);
            float targetHeight = this.mainHandItem != player.getMainHandItem()
                    ? 0.0F
                    : attackAnim * attackAnim * attackAnim;
            return this.mainHandHeight + original.call(targetHeight - this.mainHandHeight, -0.4F, 0.4F);
        }
        return original.call(value, min, max);
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 1)
    )
    private float vme$keepOffHandMapVisibleInBoat(
            float value,
            float min,
            float max,
            Operation<Float> original,
            @Local(argsOnly = true) LocalPlayer player
    ) {
        if (vme$isHeldMapLike(this.offHandItem)) {
            float targetHeight = this.offHandItem != player.getOffhandItem() ? 0.0F : 1.0F;
            return this.offHandHeight + original.call(targetHeight - this.offHandHeight, -0.4F, 0.4F);
        }
        return original.call(value, min, max);
    }
}
