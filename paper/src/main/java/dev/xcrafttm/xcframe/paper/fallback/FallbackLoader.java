package dev.xcrafttm.xcframe.paper.fallback;

import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.sync.FrameViewer;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * Creates the map fallback when PacketEvents is installed. PacketEvents classes are only touched inside
 * {@link MapViewer}, so the plugin runs (HD only) without it.
 */
public final class FallbackLoader {

    private FallbackLoader() {
    }

    public static @Nullable FrameViewer load(XCFramePlugin plugin, FrameManager frames, MediaLibrary library,
                                             BiConsumer<Player, UUID> onShiftRightClick) {
        if (!Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            plugin.getLogger().warning("PacketEvents is not installed: players without the XCFrame mod will not see "
                    + "any images. Install PacketEvents 2.14+ for the map fallback.");
            return null;
        }
        try {
            return new MapViewer(plugin, frames, library, onShiftRightClick);
        } catch (LinkageError e) {
            plugin.getLogger().warning("This PacketEvents version does not work with XCFrame (" + e
                    + "). The map fallback is off.");
            return null;
        }
    }
}
