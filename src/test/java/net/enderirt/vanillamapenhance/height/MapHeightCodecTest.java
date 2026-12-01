package net.enderirt.vanillamapenhance.height;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapHeightCodecTest {
    private static short[] sampleTile() {
        short[] heights = new short[MapHeightCodec.PIXELS];
        for (int i = 0; i < heights.length; i++) {
            int x = i % 128;
            int z = i / 128;
            heights[i] = (short) (64 + (x * 7 + z * 3) % 90 - 40);
        }
        heights[0] = MapHeightCodec.UNKNOWN;
        heights[5] = -64;
        heights[6] = 319;
        return heights;
    }

    @Test
    void planarRoundTrip() {
        short[] heights = sampleTile();
        assertArrayEquals(heights, MapHeightCodec.fromPlanar(MapHeightCodec.toPlanar(heights)));
    }

    @Test
    void compressedRoundTrip() {
        short[] heights = sampleTile();
        byte[] compressed = MapHeightCodec.compress(heights);
        assertTrue(compressed.length < MapHeightCodec.RAW_BYTES);
        assertArrayEquals(heights, MapHeightCodec.decompress(compressed));
    }

    @Test
    void rejectsWrongSizes() {
        assertNull(MapHeightCodec.fromPlanar(new byte[10]));
        assertNull(MapHeightCodec.decompress(deflate(new byte[MapHeightCodec.RAW_BYTES - 1])));
        assertNull(MapHeightCodec.decompress(deflate(new byte[MapHeightCodec.RAW_BYTES + 1])));
    }

    @Test
    void rejectsGarbageAndTruncatedStreams() {
        assertNull(MapHeightCodec.decompress(new byte[] {1, 2, 3, 4, 5}));
        byte[] compressed = MapHeightCodec.compress(sampleTile());
        assertNull(MapHeightCodec.decompress(Arrays.copyOf(compressed, compressed.length / 2)));
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater();
        deflater.setInput(raw);
        deflater.finish();
        byte[] buffer = new byte[raw.length + 64];
        int n = deflater.deflate(buffer);
        deflater.end();
        return Arrays.copyOf(buffer, n);
    }
}
