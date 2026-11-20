package dev.xcrafttm.xcframe.paper.wand;

import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;

/**
 * Selection wand: left-click sets corner 1, right-click corner 2, both on the same face plane. The next
 * {@code /xcf place} fills that rectangle.
 */
public final class Wand implements Listener {

    private record Corner(String world, int x, int y, int z, Facing facing) {
    }

    private final XCFramePlugin plugin;
    private final NamespacedKey key;
    private final Map<UUID, Corner[]> selections = new HashMap<>();

    public Wand(XCFramePlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "wand");
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        item.editMeta(meta -> {
            meta.displayName(plugin.messages().component("wand.name").decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    plugin.messages().component("wand.lore-left").decoration(TextDecoration.ITALIC, false),
                    plugin.messages().component("wand.lore-right").decoration(TextDecoration.ITALIC, false),
                    plugin.messages().component("wand.lore-place").decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private boolean isWand(@Nullable ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !isWand(event.getItem())) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_BLOCK && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        event.setCancelled(true);
        Block block = event.getClickedBlock();
        Facing facing = FrameService.facing(event.getBlockFace());
        if (block == null || facing == null) {
            return;
        }
        Player player = event.getPlayer();
        int index = action == Action.LEFT_CLICK_BLOCK ? 0 : 1;
        Corner corner = new Corner(ViewTracker.worldKey(block.getWorld()), block.getX(), block.getY(), block.getZ(),
                facing);
        Corner[] selection = selections.computeIfAbsent(player.getUniqueId(), id -> new Corner[2]);
        selection[index] = corner;
        plugin.messages().send(player, index == 0 ? "wand.corner1" : "wand.corner2",
                Messages.arg("x", block.getX()), Messages.arg("y", block.getY()), Messages.arg("z", block.getZ()));
        FrameService.Target target = selection(player);
        if (target != null && target.size() != null) {
            plugin.messages().send(player, "wand.ready",
                    Messages.arg("size", FrameService.fmt(target.size()[0]) + " × " + FrameService.fmt(target.size()[1])));
        } else if (selection[0] != null && selection[1] != null) {
            plugin.messages().send(player, "wand.not-plane");
        }
    }

    /** The selected rectangle as a placement target, or null if incomplete or not on one plane. */
    public FrameService.@Nullable Target selection(Player player) {
        Corner[] selection = selections.get(player.getUniqueId());
        if (selection == null || selection[0] == null || selection[1] == null) {
            return null;
        }
        Corner a = selection[0];
        Corner b = selection[1];
        if (!a.world().equals(b.world()) || a.facing() != b.facing()) {
            return null;
        }
        int rotation = FrameGeometry.rotationForPlayer(a.facing(), FrameService.horizontalIndex(player));
        FrameGeometry.Span span = FrameGeometry.span(a.x(), a.y(), a.z(), b.x(), b.y(), b.z(), a.facing(), rotation);
        if (span == null) {
            return null;
        }
        return new FrameService.Target(a.world(), span.x(), span.y(), span.z(), a.facing(), rotation,
                new float[]{span.width(), span.height()});
    }

    public boolean hasSelection(Player player) {
        Corner[] selection = selections.get(player.getUniqueId());
        return selection != null && (selection[0] != null || selection[1] != null);
    }

    public void clear(Player player) {
        selections.remove(player.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }
}
