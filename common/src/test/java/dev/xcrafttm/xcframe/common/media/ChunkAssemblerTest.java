package dev.xcrafttm.xcframe.common.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ChunkAssemblerTest {

    private static byte[] data(int size) {
        byte[] data = new byte[size];
        new Random(42).nextBytes(data);
        return data;
    }

    @Test
    void reassemblesOutOfOrderChunks() {
        byte[] data = data(10_000);
        int chunkSize = 3000;
        int count = ChunkAssembler.chunkCount(data.length, chunkSize);
        assertEquals(4, count);
        ChunkAssembler assembler = new ChunkAssembler(Sha256.hex(data), count, data.length, 1_000_000);
        for (int i = count - 1; i >= 0; i--) {
            byte[] chunk = Arrays.copyOfRange(data, i * chunkSize, Math.min(data.length, (i + 1) * chunkSize));
            boolean done = assembler.accept(i, chunk);
            assertEquals(i == 0, done);
        }
        assertArrayEquals(data, assembler.assemble());
    }

    @Test
    void duplicatesAreIgnored() {
        byte[] data = data(10);
        ChunkAssembler assembler = new ChunkAssembler(Sha256.hex(data), 2, 10, 100);
        assertFalse(assembler.accept(0, Arrays.copyOfRange(data, 0, 5)));
        assertFalse(assembler.accept(0, Arrays.copyOfRange(data, 0, 5)));
        assertTrue(assembler.accept(1, Arrays.copyOfRange(data, 5, 10)));
        assertArrayEquals(data, assembler.assemble());
    }

    @Test
    void hashMismatchIsRejected() {
        byte[] data = data(10);
        ChunkAssembler assembler = new ChunkAssembler("0".repeat(64), 1, 10, 100);
        assembler.accept(0, data);
        assertThrows(IllegalArgumentException.class, assembler::assemble);
    }

    @Test
    void limitsAreEnforced() {
        assertThrows(IllegalArgumentException.class, () -> new ChunkAssembler("0".repeat(64), 1, 101, 100));
        assertThrows(IllegalArgumentException.class, () -> new ChunkAssembler("0".repeat(64), 100, 10, 100));
        ChunkAssembler assembler = new ChunkAssembler("0".repeat(64), 2, 4, 100);
        assertThrows(IllegalArgumentException.class, () -> assembler.accept(0, new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> assembler.accept(0, new byte[5]));
        assertThrows(IllegalArgumentException.class, () -> assembler.accept(2, new byte[1]));
    }

    @Test
    void frameAtLoopsOverDelays() {
        int[] delays = {100, 200, 100};
        assertEquals(0, DecodedMedia.frameAt(delays, 0));
        assertEquals(1, DecodedMedia.frameAt(delays, 100));
        assertEquals(1, DecodedMedia.frameAt(delays, 299));
        assertEquals(2, DecodedMedia.frameAt(delays, 300));
        assertEquals(0, DecodedMedia.frameAt(delays, 400));
        assertEquals(2, DecodedMedia.frameAt(delays, -50));
    }
}
