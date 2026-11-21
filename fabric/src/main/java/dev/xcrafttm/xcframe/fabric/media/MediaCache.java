package dev.xcrafttm.xcframe.fabric.media;

import dev.xcrafttm.xcframe.common.media.Sha256;
import dev.xcrafttm.xcframe.common.protocol.packet.Hashes;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.IntSupplier;
import java.util.stream.Stream;

/**
 * Hash-addressed files under {@code .minecraft/xcframe-cache/<sha256>}, shared by all servers. The modification
 * time doubles as "last used" for least-recently-used cleanup.
 */
public final class MediaCache {

    private final Path dir;
    private final IntSupplier limitMb;
    private final ExecutorService io;

    public MediaCache(Path dir, IntSupplier limitMb, ExecutorService io) {
        this.dir = dir;
        this.limitMb = limitMb;
        this.io = io;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            XCFrameClient.LOGGER.error("Cannot create cache folder {}", dir, e);
        }
        io.execute(this::cleanup);
    }

    private Path file(String hash) {
        if (!Hashes.isValid(hash)) {
            throw new IllegalArgumentException("Bad hash");
        }
        return dir.resolve(hash);
    }

    public boolean has(String hash) {
        return Files.isRegularFile(file(hash));
    }

    /** Reads a cached file and checks its hash (a damaged file is deleted and reported as missing). */
    public byte[] read(String hash) throws IOException {
        Path path = file(hash);
        byte[] data = Files.readAllBytes(path);
        if (!Sha256.hex(data).equals(hash)) {
            Files.deleteIfExists(path);
            throw new IOException("Cached file " + hash + " was damaged");
        }
        try {
            Files.setLastModifiedTime(path, FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
            // Only affects cleanup order.
        }
        return data;
    }

    /** Stores verified bytes. Runs cleanup afterwards on the IO thread. */
    public void write(String hash, byte[] data) throws IOException {
        Path target = file(hash);
        Path temp = dir.resolve(hash + ".part");
        try {
            Files.write(temp, data);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        io.execute(this::cleanup);
    }

    /** Deletes the least recently used files until the cache fits its limit. */
    public synchronized void cleanup() {
        long limit = limitMb.getAsInt() * 1024L * 1024L;
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> !p.getFileName().toString().endsWith(".part"))
                    .forEach(files::add);
        } catch (IOException e) {
            return;
        }
        long total = 0;
        for (Path f : files) {
            total += size(f);
        }
        if (total <= limit) {
            return;
        }
        files.sort(Comparator.comparingLong(MediaCache::modified));
        for (Path f : files) {
            if (total <= limit) {
                break;
            }
            long size = size(f);
            try {
                Files.deleteIfExists(f);
                total -= size;
            } catch (IOException ignored) {
                // In use or locked: try again next time.
            }
        }
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    private static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }
}
