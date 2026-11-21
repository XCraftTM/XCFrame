package dev.xcrafttm.xcframe.common.media;

import java.io.ByteArrayOutputStream;

/**
 * Collects the chunks of one file (in any order), then checks size and SHA-256 before handing out the bytes.
 */
public final class ChunkAssembler {

    private final String expectedHash;
    private final long expectedSize;
    private final byte[][] chunks;
    private int received;
    private long receivedBytes;

    /**
     * @param maxSize hard cap; a larger announced size is rejected right away
     */
    public ChunkAssembler(String expectedHash, int totalChunks, long expectedSize, long maxSize) {
        if (expectedSize <= 0 || expectedSize > maxSize) {
            throw new IllegalArgumentException("Bad size " + expectedSize + " (max " + maxSize + ")");
        }
        if (totalChunks <= 0 || totalChunks > 1_000_000 || totalChunks > expectedSize) {
            throw new IllegalArgumentException("Bad chunk count " + totalChunks);
        }
        this.expectedHash = expectedHash;
        this.expectedSize = expectedSize;
        this.chunks = new byte[totalChunks][];
    }

    public int totalChunks() {
        return chunks.length;
    }

    public int receivedChunks() {
        return received;
    }

    /** Stores a chunk. Duplicates are ignored. Returns true once every chunk is there. */
    public boolean accept(int index, byte[] data) {
        if (index < 0 || index >= chunks.length) {
            throw new IllegalArgumentException("Chunk index " + index + " out of range");
        }
        if (data.length == 0) {
            throw new IllegalArgumentException("Empty chunk");
        }
        if (chunks[index] == null) {
            receivedBytes += data.length;
            if (receivedBytes > expectedSize) {
                throw new IllegalArgumentException("More bytes than announced");
            }
            chunks[index] = data;
            received++;
        }
        return isComplete();
    }

    public boolean isComplete() {
        return received == chunks.length;
    }

    /** Joins the chunks and verifies size and hash. */
    public byte[] assemble() {
        if (!isComplete()) {
            throw new IllegalStateException("Missing chunks: " + (chunks.length - received));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) expectedSize);
        for (byte[] chunk : chunks) {
            out.writeBytes(chunk);
        }
        byte[] data = out.toByteArray();
        if (data.length != expectedSize) {
            throw new IllegalArgumentException("Size " + data.length + " does not match " + expectedSize);
        }
        String hash = Sha256.hex(data);
        if (!hash.equals(expectedHash)) {
            throw new IllegalArgumentException("Hash mismatch");
        }
        return data;
    }

    /** Number of chunks needed for {@code size} bytes. */
    public static int chunkCount(long size, int chunkSize) {
        return (int) Math.max(1, (size + chunkSize - 1) / chunkSize);
    }
}
