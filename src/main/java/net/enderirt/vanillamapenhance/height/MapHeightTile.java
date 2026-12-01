package net.enderirt.vanillamapenhance.height;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.enderirt.vanillamapenhance.VanillaMapEnhanceMod;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Server-side surface heights of one scale-0 map tile, recorded by {@code MapItemMixin} for exactly
 * the pixels whose color {@code MapItem#update} writes, so heights always match the map colors.
 *
 * <p>Stored apart from {@code MapItemSavedData} (in {@code data/vanilla_map_enhance/map_heights/...})
 * so that removing the mod leaves vanilla maps untouched. Tiles are keyed by location
 * ({@code dimension + grid}), not by map ID: every map of the same area shares one height tile.
 */
public class MapHeightTile extends SavedData {
    private static final Supplier<MapHeightTile> CONSTRUCTOR = MapHeightTile::new;

    public static final Codec<MapHeightTile> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.BYTE_BUFFER.optionalFieldOf("heights", ByteBuffer.allocate(0))
                            .forGetter(tile -> ByteBuffer.wrap(MapHeightCodec.toPlanar(tile.heights))),
                    Codec.INT.optionalFieldOf("revision", 0)
                            .forGetter(tile -> tile.revision)
            ).apply(instance, MapHeightTile::new)
    );

    private final short[] heights = new short[MapHeightCodec.PIXELS];
    private int revision;
    private boolean changedInUpdate;

    public MapHeightTile() {
        Arrays.fill(this.heights, MapHeightCodec.UNKNOWN);
    }

    private MapHeightTile(ByteBuffer planar, int revision) {
        this();
        byte[] bytes = new byte[planar.remaining()];
        planar.duplicate().get(bytes);
        short[] decoded = MapHeightCodec.fromPlanar(bytes);
        if (decoded != null) {
            System.arraycopy(decoded, 0, this.heights, 0, MapHeightCodec.PIXELS);
        }
        this.revision = revision;
    }

    public static SavedDataType<MapHeightTile> type(ResourceKey<Level> dimension, int gridX, int gridZ) {
        Identifier dim = dimension.identifier();
        String path = String.format(
                Locale.ROOT,
                "map_heights/%s/%s/%d_%d",
                dim.getNamespace(),
                dim.getPath(),
                gridX,
                gridZ
        );
        return new SavedDataType<>(VanillaMapEnhanceMod.id(path), CONSTRUCTOR, CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);
    }

    public static @Nullable MapHeightTile get(MinecraftServer server, ResourceKey<Level> dimension, int gridX, int gridZ) {
        return server.getDataStorage().get(type(dimension, gridX, gridZ));
    }

    public static MapHeightTile getOrCreate(MinecraftServer server, ResourceKey<Level> dimension, int gridX, int gridZ) {
        return server.getDataStorage().computeIfAbsent(type(dimension, gridX, gridZ));
    }

    /** Records the surface Y of tile pixel {@code index} ({@code z * 128 + x}) during a map update. */
    public void record(int index, int surfaceY) {
        if (index < 0 || index >= MapHeightCodec.PIXELS) {
            return;
        }
        short value = (short) Math.max(Short.MIN_VALUE + 1, Math.min(Short.MAX_VALUE, surfaceY));
        if (this.heights[index] != value) {
            this.heights[index] = value;
            this.changedInUpdate = true;
        }
    }

    /** Ends one {@code MapItem#update} pass: bumps the revision once if any pixel changed. */
    public void finishUpdate() {
        if (this.changedInUpdate) {
            this.changedInUpdate = false;
            this.revision++;
            this.setDirty();
        }
    }

    public int revision() {
        return this.revision;
    }

    public short[] heightsView() {
        return this.heights;
    }
}
