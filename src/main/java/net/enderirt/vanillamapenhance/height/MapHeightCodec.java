package net.enderirt.vanillamapenhance.height;

import net.enderirt.vanillamapenhance.mapbook.MapGridMath;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Binary layout shared by the saved height tiles and the network payload.
 *
 * <p>A tile is {@code 128 x 128} signed 16-bit surface Y values ({@link #UNKNOWN} for pixels never
 * scanned), stored byte-planar: all high bytes first, then all low bytes. Terrain heights rarely
 * leave a 256-block band, so the high-byte plane is nearly constant and compresses to almost nothing.
 */
public final class MapHeightCodec {
    public static final short UNKNOWN = Short.MIN_VALUE;
    public static final int PIXELS = MapGridMath.TILE_SIZE * MapGridMath.TILE_SIZE;
    public static final int RAW_BYTES = PIXELS * 2;

    private MapHeightCodec() {
    }

    public static byte[] toPlanar(short[] heights) {
        byte[] out = new byte[RAW_BYTES];
        for (int i = 0; i < PIXELS; i++) {
            short h = heights[i];
            out[i] = (byte) (h >> 8);
            out[PIXELS + i] = (byte) h;
        }
        return out;
    }

    /** Returns {@code null} when {@code planar} does not have the exact tile size. */
    public static short @Nullable [] fromPlanar(byte[] planar) {
        if (planar.length != RAW_BYTES) {
            return null;
        }
        short[] heights = new short[PIXELS];
        for (int i = 0; i < PIXELS; i++) {
            heights[i] = (short) ((planar[i] << 8) | (planar[PIXELS + i] & 0xFF));
        }
        return heights;
    }

    public static byte[] compress(short[] heights) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(toPlanar(heights));
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            byte[] buffer = new byte[4096];
            while (!deflater.finished()) {
                int n = deflater.deflate(buffer);
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /**
     * Inflates a payload produced by {@link #compress}. Returns {@code null} for malformed input,
     * including streams that would inflate past the fixed tile size.
     */
    public static short @Nullable [] decompress(byte[] compressed) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(compressed);
            byte[] raw = new byte[RAW_BYTES];
            int filled = 0;
            while (!inflater.finished()) {
                if (filled == RAW_BYTES) {
                    // The output is full: the stream must end here, without any extra byte
                    if (inflater.inflate(new byte[1]) > 0 || !inflater.finished()) {
                        return null;
                    }
                    break;
                }
                int n = inflater.inflate(raw, filled, RAW_BYTES - filled);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    return null;
                }
                filled += n;
            }
            return filled == RAW_BYTES ? fromPlanar(raw) : null;
        } catch (DataFormatException e) {
            return null;
        } finally {
            inflater.end();
        }
    }
}
