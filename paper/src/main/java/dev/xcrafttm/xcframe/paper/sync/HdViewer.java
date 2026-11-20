package dev.xcrafttm.xcframe.paper.sync;

import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameAddPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameRemovePacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameSyncPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameUpdatePacket;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FramePermissions;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.net.Network;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.bukkit.entity.Player;

/** Modded clients: frame data over the plugin channel; the mod fetches the media itself. */
public final class HdViewer implements FrameViewer {

    private final Network network;
    private final MediaLibrary library;

    public HdViewer(Network network, MediaLibrary library) {
        this.network = network;
        this.library = library;
    }

    private FrameData data(Player player, Frame frame, MediaInfo media) {
        return frame.toData(media, FramePermissions.canEdit(player, frame));
    }

    @Override
    public void sync(Player player, String world, Collection<Frame> frames) {
        List<FrameData> list = new ArrayList<>();
        for (Frame frame : frames) {
            MediaInfo media = library.byHash(frame.mediaHash());
            if (media != null) {
                list.add(data(player, frame, media));
            }
            if (list.size() >= FrameSyncPacket.MAX_FRAMES) {
                break;
            }
        }
        network.send(player, new FrameSyncPacket(world, list));
    }

    @Override
    public void show(Player player, Frame frame, MediaInfo media) {
        network.send(player, new FrameAddPacket(data(player, frame, media)));
    }

    @Override
    public void update(Player player, Frame old, Frame now, MediaInfo media) {
        network.send(player, new FrameUpdatePacket(data(player, now, media)));
    }

    @Override
    public void hide(Player player, Frame frame) {
        network.send(player, new FrameRemovePacket(frame.id()));
    }

    @Override
    public void reset(Player player) {
        // Nothing kept per player.
    }
}
