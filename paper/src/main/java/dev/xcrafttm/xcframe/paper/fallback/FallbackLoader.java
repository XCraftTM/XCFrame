package dev.xcrafttm.xcframe.paper.fallback;

import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.sync.FrameViewer;
import org.jspecify.annotations.Nullable;

/** Creates the map fallback when PacketEvents is installed. */
public final class FallbackLoader {

    private FallbackLoader() {
    }

    public static @Nullable FrameViewer load(XCFramePlugin plugin, FrameManager frames, MediaLibrary library) {
        return null;
    }
}
