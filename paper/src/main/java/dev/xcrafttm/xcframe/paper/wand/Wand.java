package dev.xcrafttm.xcframe.paper.wand;

import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;

/**
 * Selection wand: left-click sets corner 1, right-click corner 2, both on the same face plane. The next
 * {@code /xcf place} fills that rectangle. Shows an aqua particle outline to the holder while selected.
 */
public final class Wand implements Listener {

    private static final long EXPIRE_MS = 10 * 60_000L;
    private static final double PARTICLE_RANGE_SQ = 64.0 * 64.0;
    private static final int MAX_PARTICLES_PER_EDGE = 40;
    private static final Particle.DustOptions DUST = new Particle.DustOptions(Color.fromRGB(0x2EE6D6), 0.85f);

    private record Corner(String world, int x, int y, int z, Facing facing) {
    }

    private static final class Selection {
        final Corner[] corners = new Corner[2];
        long updatedAt = System.currentTimeMillis();

        boolean expired(long now) {
            return now - updatedAt > EXPIRE_MS;
        }
    }

    private final XCFramePlugin plugin;
    private final NamespacedKey key;
    private final Map<UUID, Selection> selections = new HashMap<>();

    public Wand(XCFramePlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "wand");
        Bukkit.getScheduler().runTaskTimer(plugin, this::showParticles, 10, 10);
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

    public boolean isWand(@Nullable ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private boolean holdingWand(Player player) {
        var inv = player.getInventory();
        return isWand(inv.getItemInMainHand()) || isWand(inv.getItemInOffHand());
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
        Selection selection = selections.computeIfAbsent(player.getUniqueId(), id -> new Selection());
        selection.corners[index] = corner;
        selection.updatedAt = System.currentTimeMillis();
        plugin.messages().send(player, index == 0 ? "wand.corner1" : "wand.corner2",
                Messages.arg("x", block.getX()), Messages.arg("y", block.getY()), Messages.arg("z", block.getZ()));
        FrameService.Target target = selection(player);
        if (target != null && target.size() != null) {
            plugin.messages().send(player, "wand.ready",
                    Messages.arg("size", FrameService.fmt(target.size()[0]) + " × " + FrameService.fmt(target.size()[1])));
        } else if (selection.corners[0] != null && selection.corners[1] != null) {
            plugin.messages().send(player, "wand.not-plane");
        }
    }

    /** The selected rectangle as a placement target, or null if incomplete, expired, or not on one plane. */
    public FrameService.@Nullable Target selection(Player player) {
        Selection selection = active(player.getUniqueId());
        if (selection == null || selection.corners[0] == null || selection.corners[1] == null) {
            return null;
        }
        Corner a = selection.corners[0];
        Corner b = selection.corners[1];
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
        Selection selection = active(player.getUniqueId());
        return selection != null && (selection.corners[0] != null || selection.corners[1] != null);
    }

    private @Nullable Selection active(UUID id) {
        Selection selection = selections.get(id);
        if (selection != null && selection.expired(System.currentTimeMillis())) {
            selections.remove(id);
            return null;
        }
        return selection;
    }

    public boolean clear(Player player) {
        return selections.remove(player.getUniqueId()) != null;
    }

    private void showParticles() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Selection>> it = selections.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Selection> entry = it.next();
            Selection sel = entry.getValue();
            if (sel.expired(now)) {
                it.remove();
                continue;
            }
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !holdingWand(player)) {
                continue;
            }
            String world = ViewTracker.worldKey(player.getWorld());
            FrameService.Target target = selection(player);
            if (target != null && target.size() != null && target.world().equals(world)) {
                FrameGeometry g = new FrameGeometry(target.x(), target.y(), target.z(), target.facing(),
                        target.rotation(), target.size()[0], target.size()[1], 0, 0, 0.08);
                if (withinRange(player, g.center())) {
                    outline(player, g, target.size()[0], target.size()[1]);
                }
            } else {
                for (Corner c : sel.corners) {
                    if (c != null && c.world().equals(world)) {
                        FrameGeometry g = new FrameGeometry(c.x(), c.y(), c.z(), c.facing(), 0, 1, 1, 0, 0, 0.08);
                        if (withinRange(player, g.center())) {
                            outline(player, g, 1, 1);
                        }
                    }
                }
            }
        }
    }

    private static boolean withinRange(Player player, Vec3 point) {
        var loc = player.getLocation();
        return point.distanceSquared(new Vec3(loc.getX(), loc.getY(), loc.getZ())) <= PARTICLE_RANGE_SQ;
    }

    private static void outline(Player player, FrameGeometry g, double width, double height) {
        double stepU = Math.max(0.5, width / MAX_PARTICLES_PER_EDGE);
        double stepV = Math.max(0.5, height / MAX_PARTICLES_PER_EDGE);
        for (double u = 0; u <= width + 1e-6; u += stepU) {
            double cu = Math.min(u, width);
            spawn(player, g.point(cu, 0));
            spawn(player, g.point(cu, height));
        }
        for (double v = stepV; v < height - 1e-6; v += stepV) {
            spawn(player, g.point(0, v));
            spawn(player, g.point(width, v));
        }
    }

    private static void spawn(Player player, Vec3 p) {
        player.spawnParticle(Particle.DUST, p.x(), p.y(), p.z(), 1, 0, 0, 0, 0, DUST);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }
}
