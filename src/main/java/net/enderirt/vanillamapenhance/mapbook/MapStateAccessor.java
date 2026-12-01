package net.enderirt.vanillamapenhance.mapbook;

/**
 * Duck interface implemented by {@code MapItemSavedDataMixin} to populate map center coordinates
 * on the client.
 *
 * <p>Adapted from {@code MapStateAccessor} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
public interface MapStateAccessor {
    void vme$setCenter(int centerX, int centerZ);
}
