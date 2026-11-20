package dev.xcrafttm.xcframe.paper.media;

import dev.xcrafttm.xcframe.common.model.MediaType;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One library entry. {@code source} is the original URL or file name (shown in /xcf info for auditing).
 */
public record MediaInfo(
        String hash,
        MediaType type,
        int width,
        int height,
        int frameCount,
        long durationMs,
        long sizeBytes,
        String name,
        @Nullable UUID uploader,
        @Nullable String uploaderName,
        String source,
        long created
) {

    public String fileName() {
        return hash + "." + type.extension();
    }

    public MediaInfo withName(String newName) {
        return new MediaInfo(hash, type, width, height, frameCount, durationMs, sizeBytes, newName, uploader,
                uploaderName, source, created);
    }
}
