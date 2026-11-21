package dev.xcrafttm.xcframe.paper.frame;

import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import java.util.UUID;

/** A placed frame as stored in SQLite. Immutable; edits create a copy. */
public record Frame(
        UUID id,
        String world,
        int x,
        int y,
        int z,
        Facing facing,
        int rotation,
        float width,
        float height,
        float offsetU,
        float offsetV,
        String mediaHash,
        FitMode fit,
        boolean fullBright,
        TextureFilter filter,
        long animStart,
        UUID owner,
        String ownerName,
        long created
) {

    public FrameGeometry geometry() {
        return new FrameGeometry(x, y, z, facing, rotation, width, height, offsetU, offsetV);
    }

    public FrameData toData(MediaInfo media, boolean editable) {
        return new FrameData(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, mediaHash,
                media.name(), media.type(), media.width(), media.height(), animStart, fit, fullBright, filter,
                editable);
    }

    public Frame withMedia(String hash, long newAnimStart) {
        return new Frame(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, hash, fit,
                fullBright, filter, newAnimStart, owner, ownerName, created);
    }

    public Frame withSize(float newWidth, float newHeight) {
        return new Frame(id, world, x, y, z, facing, rotation, newWidth, newHeight, offsetU, offsetV, mediaHash, fit,
                fullBright, filter, animStart, owner, ownerName, created);
    }

    public Frame withOffset(float u, float v) {
        return new Frame(id, world, x, y, z, facing, rotation, width, height, u, v, mediaHash, fit, fullBright,
                filter, animStart, owner, ownerName, created);
    }

    public Frame withRotation(int newRotation) {
        return new Frame(id, world, x, y, z, facing, newRotation & 3, width, height, offsetU, offsetV, mediaHash, fit,
                fullBright, filter, animStart, owner, ownerName, created);
    }

    public Frame withFit(FitMode newFit) {
        return new Frame(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, mediaHash, newFit,
                fullBright, filter, animStart, owner, ownerName, created);
    }

    public Frame withFullBright(boolean value) {
        return new Frame(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, mediaHash, fit, value,
                filter, animStart, owner, ownerName, created);
    }

    public Frame withFilter(TextureFilter value) {
        return new Frame(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, mediaHash, fit,
                fullBright, value, animStart, owner, ownerName, created);
    }

    /** Chunk of the frame's centre, for view-range checks. */
    public long chunkKey() {
        var c = geometry().center();
        return ((long) ((int) Math.floor(c.x()) >> 4) << 32) | (((int) Math.floor(c.z()) >> 4) & 0xFFFFFFFFL);
    }
}
