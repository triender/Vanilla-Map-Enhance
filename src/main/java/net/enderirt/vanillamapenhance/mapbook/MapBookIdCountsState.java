package net.enderirt.vanillamapenhance.mapbook;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Persistent monotonic allocator for map book IDs.
 *
 * <p>Adapted from {@code MapBookIdCountsState} in Jab's Fixed Minecraft
 * ({@code https://github.com/GreenJAB/fixed-minecraft}, MIT License,
 * Copyright (c) 2025 Joshua Baikie / Green_Jab).
 */
public class MapBookIdCountsState extends SavedData {
    public static final Codec<MapBookIdCountsState> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    // Despite its name, this key stores the LAST allocated ID; kept for save compatibility.
                    Codec.INT.optionalFieldOf("next_map_book_id", -1)
                            .forGetter(state -> state.lastBookId)
            ).apply(instance, MapBookIdCountsState::new)
    );

    public static final SavedDataType<MapBookIdCountsState> TYPE = new SavedDataType<>(
            VanillaMapEnhanceMod.id("map_book/last_id"),
            MapBookIdCountsState::new,
            CODEC,
            DataFixTypes.SAVED_DATA_MAP_INDEX
    );

    private int lastBookId;

    public MapBookIdCountsState() {
        this(-1);
    }

    public MapBookIdCountsState(int lastBookId) {
        this.lastBookId = lastBookId;
    }

    public int allocateNextId() {
        this.lastBookId++;
        this.setDirty();
        return this.lastBookId;
    }
}
