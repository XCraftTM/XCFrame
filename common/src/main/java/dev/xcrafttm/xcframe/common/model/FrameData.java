package dev.xcrafttm.xcframe.common.model;

import java.util.UUID;

/**
 * Everything a client needs to draw one frame. Sizes and offsets are in blocks along the wall.
 *
 * @param world        world key, e.g. {@code minecraft:overworld}
 * @param x            anchor block (the wall block the image hangs on)
 * @param facing       outward normal of the wall face
 * @param rotation     quarter turns clockwise as seen by the viewer, 0..3
 * @param offsetU      shift along the frame's right axis, in blocks
 * @param offsetV      shift along the frame's up axis, in blocks
 * @param animStart    server epoch millis when the animation started (GIFs)
 * @param mediaWidth   pixel size of the processed media
 * @param fullBright   ignore world light
 * @param filter       sharp or smooth pixels up close
 * @param editable     whether this viewer may open the editor for it
 */
public record FrameData(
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
        String mediaName,
        MediaType mediaType,
        int mediaWidth,
        int mediaHeight,
        long animStart,
        FitMode fitMode,
        boolean fullBright,
        TextureFilter filter,
        boolean editable
) {
    public FrameData {
        if (rotation < 0 || rotation > 3) {
            throw new IllegalArgumentException("rotation must be 0..3");
        }
    }

    public FrameData withEditable(boolean value) {
        return new FrameData(id, world, x, y, z, facing, rotation, width, height, offsetU, offsetV, mediaHash,
                mediaName, mediaType, mediaWidth, mediaHeight, animStart, fitMode, fullBright, filter, value);
    }
}
