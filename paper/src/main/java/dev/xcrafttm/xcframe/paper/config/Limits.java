package dev.xcrafttm.xcframe.paper.config;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import java.util.Map;
import org.bukkit.permissions.Permissible;

/** Per-player limits. {@link #UNLIMITED} for admins. */
public record Limits(int maxFrames, double maxWidth, double maxHeight, long maxFileBytes) {

    public static final Limits UNLIMITED = new Limits(Integer.MAX_VALUE, 256, 256, Long.MAX_VALUE);

    /** Highest value of every field over the groups the player has {@code xcframe.limit.<group>} for. */
    public static Limits resolve(Permissible player, Map<String, Limits> groups) {
        if (player.hasPermission(XCFrameConstants.NAMESPACE + ".admin")) {
            return UNLIMITED;
        }
        Limits result = groups.get("default");
        for (Map.Entry<String, Limits> entry : groups.entrySet()) {
            if (!entry.getKey().equals("default")
                    && player.hasPermission(XCFrameConstants.NAMESPACE + ".limit." + entry.getKey())) {
                result = result.max(entry.getValue());
            }
        }
        return result;
    }

    Limits max(Limits o) {
        return new Limits(Math.max(maxFrames, o.maxFrames), Math.max(maxWidth, o.maxWidth),
                Math.max(maxHeight, o.maxHeight), Math.max(maxFileBytes, o.maxFileBytes));
    }
}
