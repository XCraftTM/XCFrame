package dev.xcrafttm.xcframe.paper.frame;

import dev.xcrafttm.xcframe.paper.config.Permissions;
import org.bukkit.entity.Player;

/** Who may change which frame. Game mode never matters. */
public final class FramePermissions {

    private FramePermissions() {
    }

    public static boolean canEdit(Player player, Frame frame) {
        return player.hasPermission(Permissions.EDIT_ANY)
                || (frame.owner().equals(player.getUniqueId()) && player.hasPermission(Permissions.EDIT_OWN));
    }

    public static boolean canRemove(Player player, Frame frame) {
        return player.hasPermission(Permissions.REMOVE_ANY)
                || (frame.owner().equals(player.getUniqueId()) && player.hasPermission(Permissions.REMOVE_OWN));
    }
}
