package net.enderirt.vanillamapenhance.mapbook;

import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public record MapTileEntry(MapId id, MapItemSavedData data) {
}
