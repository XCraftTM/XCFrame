package dev.xcrafttm.xcframe.paper.media;

import dev.xcrafttm.xcframe.common.media.Sha256;
import dev.xcrafttm.xcframe.common.protocol.packet.Hashes;
import dev.xcrafttm.xcframe.paper.storage.MediaStore;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The shared media library: every image and GIF is stored once under {@code media/<sha256>.<ext>} and is visible to
 * everyone. Imports (download, decode, scale, encode) run on one background thread so a burst of imports cannot eat
 * all memory or CPU.
 */
public final class MediaLibrary implements AutoCloseable {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private final Path dir;
    private final MediaStore store;
    private final ExecutorService importer;
    private final Map<String, MediaInfo> byHash = new ConcurrentHashMap<>();
    private final Map<String, MediaInfo> byName = new ConcurrentHashMap<>();
    private volatile MediaProcessor.Settings settings;
    private volatile UrlFetcher fetcher;

    public MediaLibrary(Path dir, MediaStore store, MediaProcessor.Settings settings, UrlFetcher fetcher)
            throws IOException, SQLException {
        this.dir = dir;
        this.store = store;
        this.settings = settings;
        this.fetcher = fetcher;
        Files.createDirectories(dir);
        this.importer = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "XCFrame-Import");
            thread.setDaemon(true);
            return thread;
        });
        for (MediaInfo info : store.loadAll()) {
            byHash.put(info.hash(), info);
            byName.put(info.name(), info);
        }
    }

    public void reconfigure(MediaProcessor.Settings newSettings, UrlFetcher newFetcher) {
        this.settings = newSettings;
        this.fetcher = newFetcher;
    }

    public int size() {
        return byHash.size();
    }

    public @Nullable MediaInfo byHash(String hash) {
        return byHash.get(hash);
    }

    /** Finds an entry by short name or hash; URLs are not handled here. */
    public @Nullable MediaInfo find(String ref) {
        String key = ref.trim().toLowerCase(Locale.ROOT);
        MediaInfo info = byName.get(key);
        if (info == null && Hashes.isValid(key)) {
            info = byHash.get(key);
        }
        return info;
    }

    /** True if {@code ref} names a library entry (no download needed). */
    public boolean isKnown(String ref) {
        return find(ref) != null;
    }

    public Path file(MediaInfo info) {
        return dir.resolve(info.fileName());
    }

    public byte[] read(MediaInfo info) throws IOException {
        return Files.readAllBytes(file(info));
    }

    /** Newest first, optionally filtered by a name fragment. */
    public List<MediaInfo> list(String query, int limit) {
        String q = query.toLowerCase(Locale.ROOT);
        return byHash.values().stream()
                .filter(m -> q.isEmpty() || m.name().contains(q))
                .sorted(Comparator.comparingLong(MediaInfo::created).reversed())
                .limit(limit)
                .toList();
    }

    public List<String> names() {
        return new ArrayList<>(byName.keySet());
    }

    /** Downloads a URL and imports it. */
    public CompletableFuture<MediaInfo> importUrl(String url, long maxBytes, @Nullable UUID uploader,
                                                  @Nullable String uploaderName) {
        return supply(() -> {
            byte[] raw = fetcher.fetch(url, maxBytes);
            return importNow(raw, url, nameFromSource(url), uploader, uploaderName);
        });
    }

    /** Imports a file that is already in memory (upload). */
    public CompletableFuture<MediaInfo> importBytes(byte[] raw, String fileName, @Nullable UUID uploader,
                                                    @Nullable String uploaderName) {
        return supply(() -> importNow(raw, fileName, nameFromSource(fileName), uploader, uploaderName));
    }

    private MediaInfo importNow(byte[] raw, String source, String wantedName, @Nullable UUID uploader,
                                @Nullable String uploaderName) throws IOException {
        MediaProcessor.Processed processed = MediaProcessor.process(raw, settings);
        String hash = Sha256.hex(processed.data());
        MediaInfo existing = byHash.get(hash);
        if (existing != null) {
            return existing;
        }
        MediaInfo info = new MediaInfo(hash, processed.type(), processed.width(), processed.height(),
                processed.frameCount(), processed.durationMs(), processed.data().length,
                wantedName, uploader, uploaderName, truncate(source, 512), System.currentTimeMillis());
        Path target = file(info);
        Path temp = dir.resolve(hash + ".tmp");
        try {
            Files.write(temp, processed.data());
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        synchronized (this) {
            MediaInfo raced = byHash.get(hash);
            if (raced != null) {
                return raced;
            }
            info = info.withName(uniqueName(wantedName));
            byHash.put(hash, info);
            byName.put(info.name(), info);
            store.save(info);
            return info;
        }
    }

    /** Gives an entry a new short name. Returns false if the name is invalid or taken. */
    public synchronized boolean rename(MediaInfo info, String newName) {
        String name = newName.toLowerCase(Locale.ROOT);
        if (!NAME.matcher(name).matches() || byName.containsKey(name)) {
            return false;
        }
        MediaInfo current = byHash.get(info.hash());
        if (current == null) {
            return false;
        }
        MediaInfo renamed = current.withName(name);
        byName.remove(current.name());
        byName.put(name, renamed);
        byHash.put(current.hash(), renamed);
        store.save(renamed);
        return true;
    }

    /** Deletes an entry and its file. The caller checks that no frame uses it. */
    public synchronized void delete(MediaInfo info) {
        MediaInfo removed = byHash.remove(info.hash());
        if (removed == null) {
            return;
        }
        byName.remove(removed.name());
        store.delete(removed.hash());
        importer.execute(() -> {
            try {
                Files.deleteIfExists(file(removed));
            } catch (IOException ignored) {
                // A stale file is harmless and gets reused if the same media is imported again.
            }
        });
    }

    public static boolean isValidName(String name) {
        return NAME.matcher(name).matches();
    }

    static String nameFromSource(String source) {
        String s = source;
        int query = s.indexOf('?');
        if (query >= 0) {
            s = s.substring(0, query);
        }
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        s = s.substring(slash + 1);
        int dot = s.lastIndexOf('.');
        if (dot > 0) {
            s = s.substring(0, dot);
        }
        s = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 24) {
            s = s.substring(0, 24);
        }
        return s.isEmpty() ? "image" : s;
    }

    private synchronized String uniqueName(String base) {
        if (!byName.containsKey(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            String candidate = base + "-" + i;
            if (!byName.containsKey(candidate)) {
                return candidate;
            }
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    @FunctionalInterface
    private interface IoSupplier<T> {
        T get() throws IOException;
    }

    private <T> CompletableFuture<T> supply(IoSupplier<T> task) {
        Supplier<T> wrapped = () -> {
            try {
                return task.get();
            } catch (IOException e) {
                throw new MediaException(e.getMessage());
            } catch (OutOfMemoryError e) {
                throw new MediaException("Not enough memory to process this file");
            } catch (RuntimeException e) {
                throw e instanceof MediaException ? e : new MediaException("Could not read this file");
            }
        };
        return CompletableFuture.supplyAsync(wrapped, importer);
    }

    @Override
    public void close() {
        importer.shutdownNow();
    }

    /** Import failure with a message that can be shown to the player. */
    public static final class MediaException extends RuntimeException {
        public MediaException(String message) {
            super(message == null ? "Unknown error" : message);
        }
    }
}
