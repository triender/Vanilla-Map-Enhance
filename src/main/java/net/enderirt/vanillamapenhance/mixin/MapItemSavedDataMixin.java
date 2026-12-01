package net.enderirt.vanillamapenhance.mixin;

import net.enderirt.vanillamapenhance.mapbook.MapStateAccessor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Exposes mutable access to {@code centerX} and {@code centerZ} on client map states.
 *
 * <p>Adapted from {@code MapItemSavedDataMixin} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
@Mixin(MapItemSavedData.class)
public abstract class MapItemSavedDataMixin implements MapStateAccessor {
    @Shadow
    @Final
    @Mutable
    public int centerX;

    @Shadow
    @Final
    @Mutable
    public int centerZ;

    @Override
    public void vme$setCenter(int centerX, int centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
    }
}
