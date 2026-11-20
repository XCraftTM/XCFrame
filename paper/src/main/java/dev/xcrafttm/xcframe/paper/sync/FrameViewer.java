package dev.xcrafttm.xcframe.paper.sync;

import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import java.util.Collection;
import org.bukkit.entity.Player;

/** Shows frames to one kind of client (HD packets or map fallback). */
public interface FrameViewer {

    /** The player entered a world (or connected): replace everything they see with {@code frames}. */
    void sync(Player player, String world, Collection<Frame> frames);

    void show(Player player, Frame frame, MediaInfo media);

    void update(Player player, Frame old, Frame now, MediaInfo media);

    void hide(Player player, Frame frame);

    /** Forget per-player state (quit, switch to the other viewer). */
    void reset(Player player);
}
