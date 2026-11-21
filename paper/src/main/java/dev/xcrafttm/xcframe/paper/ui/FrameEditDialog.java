package dev.xcrafttm.xcframe.paper.ui;

import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.frame.FramePermissions;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.net.Session;
import dev.xcrafttm.xcframe.paper.net.SessionManager;
import dev.xcrafttm.xcframe.paper.text.Messages;
import dev.xcrafttm.xcframe.paper.wand.Wand;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Native Paper Dialog editor for players without the XCFrame mod (and via {@code /xcf edit}). Triggered on
 * Shift + Right-Click on a placed frame (via fake-entity packets from {@code MapViewer} or block/air raycast).
 */
public final class FrameEditDialog implements Listener {

    private static final long OPEN_COOLDOWN_MS = 250;
    private static final double INTERACT_REACH = 6.0;

    private final XCFramePlugin plugin;
    private final SessionManager sessions;
    private final FrameManager frames;
    private final FrameService service;
    private final MediaLibrary library;
    private final Wand wand;
    private final Map<UUID, Long> lastOpen = new HashMap<>();

    public FrameEditDialog(XCFramePlugin plugin, SessionManager sessions, FrameManager frames, FrameService service,
                           MediaLibrary library, Wand wand) {
        this.plugin = plugin;
        this.sessions = sessions;
        this.frames = frames;
        this.service = service;
        this.library = library;
        this.wand = wand;
    }

    private Messages msg() {
        return plugin.messages();
    }

    private boolean isVanilla(Player player) {
        Session session = sessions.get(player);
        return session == null || !session.modded();
    }

    private boolean allowOpen(Player player) {
        long now = System.currentTimeMillis();
        Long last = lastOpen.get(player.getUniqueId());
        if (last != null && now - last < OPEN_COOLDOWN_MS) {
            return false;
        }
        lastOpen.put(player.getUniqueId(), now);
        return true;
    }

    /** Called by MapViewer (main thread) when a vanilla player Shift + Right-Clicks a fake map item frame. */
    public void onEntityShiftRightClick(Player player, UUID frameId) {
        if (!player.isOnline() || !isVanilla(player) || wand.isWand(player.getInventory().getItemInMainHand())) {
            return;
        }
        Frame frame = frames.get(frameId);
        if (frame == null || !FramePermissions.canEdit(player, frame) || !allowOpen(player)) {
            return;
        }
        open(player, frame);
    }

    /** Fallback raycast when a vanilla player Shift + Right-Clicks a wall/air spot covered by a frame. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.RIGHT_CLICK_AIR) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking() || !isVanilla(player) || wand.isWand(event.getItem())) {
            return;
        }
        Frame frame = service.lookedAt(player);
        if (frame == null || !FramePermissions.canEdit(player, frame)) {
            return;
        }
        var eye = player.getEyeLocation();
        double maxDist = INTERACT_REACH + Math.max(frame.width(), frame.height()) / 2.0;
        if (frame.geometry().center().distanceSquared(
                new dev.xcrafttm.xcframe.common.geometry.Vec3(eye.getX(), eye.getY(), eye.getZ())) > maxDist * maxDist) {
            return;
        }
        event.setCancelled(true);
        if (allowOpen(player)) {
            open(player, frame);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastOpen.remove(event.getPlayer().getUniqueId());
    }

    /** Opens the native Paper edit dialog for {@code frame}. */
    public void open(Player player, Frame frame) {
        if (!FramePermissions.canEdit(player, frame)) {
            msg().send(player, "no-permission");
            return;
        }
        MediaInfo currentMedia = library.byHash(frame.mediaHash());
        String currentName = currentMedia != null ? currentMedia.name() : frame.mediaHash();
        UUID frameId = frame.id();
        UUID playerId = player.getUniqueId();

        List<DialogInput> inputs = List.of(
                DialogInput.text("media", msg().component("dialog.field.media"))
                        .width(260)
                        .maxLength(2048)
                        .initial(currentName)
                        .build(),
                DialogInput.text("width", msg().component("dialog.field.width"))
                        .width(160)
                        .maxLength(16)
                        .initial(FrameService.fmt(frame.width()))
                        .build(),
                DialogInput.text("height", msg().component("dialog.field.height"))
                        .width(160)
                        .maxLength(16)
                        .initial(FrameService.fmt(frame.height()))
                        .build(),
                DialogInput.text("offset_u", msg().component("dialog.field.offset-u"))
                        .width(160)
                        .maxLength(16)
                        .initial(FrameService.fmt(frame.offsetU()))
                        .build(),
                DialogInput.text("offset_v", msg().component("dialog.field.offset-v"))
                        .width(160)
                        .maxLength(16)
                        .initial(FrameService.fmt(frame.offsetV()))
                        .build(),
                DialogInput.singleOption("rotation", msg().component("dialog.field.rotation"), List.of(
                        SingleOptionDialogInput.OptionEntry.create("0", Component.text("0°"), frame.rotation() == 0),
                        SingleOptionDialogInput.OptionEntry.create("1", Component.text("90°"), frame.rotation() == 1),
                        SingleOptionDialogInput.OptionEntry.create("2", Component.text("180°"), frame.rotation() == 2),
                        SingleOptionDialogInput.OptionEntry.create("3", Component.text("270°"), frame.rotation() == 3)))
                        .width(160)
                        .build(),
                DialogInput.singleOption("fit", msg().component("dialog.field.fit"), List.of(
                        SingleOptionDialogInput.OptionEntry.create("FIT", msg().component("dialog.fit.fit"),
                                frame.fit() == FitMode.FIT),
                        SingleOptionDialogInput.OptionEntry.create("FILL", msg().component("dialog.fit.fill"),
                                frame.fit() == FitMode.FILL),
                        SingleOptionDialogInput.OptionEntry.create("STRETCH", msg().component("dialog.fit.stretch"),
                                frame.fit() == FitMode.STRETCH)))
                        .width(160)
                        .build(),
                DialogInput.bool("full_bright", msg().component("dialog.field.bright"))
                        .initial(frame.fullBright())
                        .build(),
                DialogInput.singleOption("filter", msg().component("dialog.field.filter"), List.of(
                        SingleOptionDialogInput.OptionEntry.create("AUTO", msg().component("dialog.filter.auto"),
                                frame.filter() == TextureFilter.AUTO),
                        SingleOptionDialogInput.OptionEntry.create("SHARP", msg().component("dialog.filter.sharp"),
                                frame.filter() == TextureFilter.SHARP),
                        SingleOptionDialogInput.OptionEntry.create("SMOOTH", msg().component("dialog.filter.smooth"),
                                frame.filter() == TextureFilter.SMOOTH)))
                        .width(160)
                        .build()
        );

        ClickCallback.Options options = ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(10))
                .build();

        List<ActionButton> actions = new ArrayList<>();
        actions.add(ActionButton.builder(msg().component("dialog.apply"))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p && p.getUniqueId().equals(playerId)) {
                        Bukkit.getScheduler().runTask(plugin, () -> applyEdit(p, frameId, currentName, view));
                    }
                }, options))
                .build());

        if (FramePermissions.canRemove(player, frame)) {
            actions.add(ActionButton.builder(msg().component("dialog.delete.button"))
                    .width(120)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p && p.getUniqueId().equals(playerId)) {
                            Bukkit.getScheduler().runTask(plugin, () -> openDeleteConfirm(p, frameId, currentName));
                        }
                    }, options))
                    .build());
        }

        ActionButton cancel = ActionButton.builder(msg().component("dialog.cancel"))
                .width(120)
                .build();

        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(msg().component("dialog.edit.title"))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(actions)
                        .columns(actions.size())
                        .exitAction(cancel)
                        .build()));

        player.showDialog(dialog);
    }

    private void openDeleteConfirm(Player player, UUID frameId, String mediaName) {
        Frame current = frames.get(frameId);
        if (current == null) {
            msg().send(player, "frame.gone");
            return;
        }
        if (!FramePermissions.canRemove(player, current)) {
            msg().send(player, "no-permission");
            return;
        }
        UUID playerId = player.getUniqueId();
        ClickCallback.Options options = ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(5))
                .build();

        ActionButton yes = ActionButton.builder(msg().component("dialog.delete.confirm"))
                .width(130)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p && p.getUniqueId().equals(playerId)) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            Frame live = frames.get(frameId);
                            if (live == null) {
                                msg().send(p, "frame.gone");
                                return;
                            }
                            report(p, service.remove(p, live));
                        });
                    }
                }, options))
                .build();
        ActionButton no = ActionButton.builder(msg().component("dialog.cancel"))
                .width(130)
                .build();

        Dialog confirm = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(msg().component("dialog.delete.title"))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(
                                msg().component("dialog.delete.body", Messages.arg("name", mediaName)))))
                        .build())
                .type(DialogType.confirmation(yes, no)));

        player.showDialog(confirm);
    }

    private void applyEdit(Player player, UUID frameId, String previousName, DialogResponseView view) {
        if (!player.isOnline()) {
            return;
        }
        Frame current = frames.get(frameId);
        if (current == null) {
            msg().send(player, "frame.gone");
            return;
        }
        Float width = parseFloat(view.getText("width"));
        Float height = parseFloat(view.getText("height"));
        Float offsetU = parseFloat(view.getText("offset_u"));
        Float offsetV = parseFloat(view.getText("offset_v"));
        if (width == null || height == null || offsetU == null || offsetV == null) {
            msg().send(player, "edit.bad-size");
            return;
        }
        int rotation = current.rotation();
        String rotText = view.getText("rotation");
        if (rotText != null) {
            try {
                rotation = Integer.parseInt(rotText.trim()) & 3;
            } catch (NumberFormatException ignored) {
                // Keep current rotation.
            }
        }
        FitMode fit = current.fit();
        String fitText = view.getText("fit");
        if (fitText != null) {
            try {
                fit = FitMode.parse(fitText.trim());
            } catch (IllegalArgumentException ignored) {
                // Keep current fit mode.
            }
        }
        Boolean bright = view.getBoolean("full_bright");
        boolean fullBright = bright != null ? bright : current.fullBright();

        TextureFilter filter = current.filter();
        String filterText = view.getText("filter");
        if (filterText != null) {
            try {
                filter = TextureFilter.parse(filterText.trim());
            } catch (IllegalArgumentException ignored) {
                // Keep current filter.
            }
        }

        FrameService.Edit edit = new FrameService.Edit(null, width, height, offsetU, offsetV, rotation, fit,
                fullBright, filter);
        String mediaText = view.getText("media");
        String trimmed = mediaText == null ? "" : mediaText.trim();
        boolean unchanged = trimmed.isEmpty()
                || trimmed.equalsIgnoreCase(previousName)
                || trimmed.equalsIgnoreCase(current.mediaHash());
        if (unchanged) {
            report(player, service.edit(player, current, edit));
            return;
        }
        if (!library.isKnown(trimmed)) {
            msg().send(player, "place.loading");
        }
        service.withMedia(player, trimmed,
                media -> report(player, service.edit(player, current, edit.withMedia(media))),
                error -> msg().send(player, "media.failed", Messages.arg("reason", error)));
    }

    private void report(Player player, FrameService.Result result) {
        if (result.ok() && result.frame() != null) {
            Frame f = result.frame();
            MediaInfo media = library.byHash(f.mediaHash());
            msg().send(player, result.key(),
                    Messages.arg("name", media == null ? "?" : media.name()),
                    Messages.arg("size", FrameService.fmt(f.width()) + " × " + FrameService.fmt(f.height())));
        } else {
            msg().send(player, result.key(), Messages.arg("limit", result.detail()));
        }
    }

    private static Float parseFloat(String text) {
        if (text == null) {
            return null;
        }
        try {
            float v = Float.parseFloat(text.trim().replace(',', '.'));
            return Float.isFinite(v) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
