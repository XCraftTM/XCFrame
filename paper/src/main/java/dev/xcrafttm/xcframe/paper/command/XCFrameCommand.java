package dev.xcrafttm.xcframe.paper.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.config.Limits;
import dev.xcrafttm.xcframe.paper.config.Permissions;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import dev.xcrafttm.xcframe.paper.text.Messages;
import dev.xcrafttm.xcframe.paper.ui.FrameEditDialog;
import dev.xcrafttm.xcframe.paper.wand.Wand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /xcf} with the aliases {@code /image} and {@code /img}. Every subcommand works under all three. */
public final class XCFrameCommand {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final XCFramePlugin plugin;
    private final FrameService service;
    private final FrameManager frames;
    private final MediaLibrary library;
    private final Wand wand;
    private final FrameEditDialog editDialog;

    public XCFrameCommand(XCFramePlugin plugin, FrameService service, FrameManager frames, MediaLibrary library,
                          Wand wand, FrameEditDialog editDialog) {
        this.plugin = plugin;
        this.service = service;
        this.frames = frames;
        this.library = library;
        this.wand = wand;
        this.editDialog = editDialog;
    }

    private Messages msg() {
        return plugin.messages();
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("xcf")
                .requires(s -> s.getSender().hasPermission(Permissions.USE))
                .executes(ctx -> help(ctx.getSource().getSender()))
                .then(Commands.literal("help").executes(ctx -> help(ctx.getSource().getSender())))
                .then(Commands.literal("place")
                        .requires(s -> s.getSender().hasPermission(Permissions.PLACE))
                        .then(Commands.argument("media", StringArgumentType.greedyString())
                                .suggests(mediaSuggestions())
                                .executes(player(this::place))))
                .then(Commands.literal("wand")
                        .requires(s -> s.getSender().hasPermission(Permissions.PLACE))
                        .executes(player((p, ctx) -> {
                            var leftover = p.getInventory().addItem(wand.create());
                            leftover.values().forEach(item -> p.getWorld().dropItemNaturally(p.getLocation(), item));
                            msg().send(p, "wand.given");
                        }))
                        .then(Commands.literal("clear")
                                .executes(player((p, ctx) -> {
                                    wand.clear(p);
                                    msg().send(p, "wand.cleared");
                                }))))
                .then(Commands.literal("remove")
                        .executes(player((p, ctx) -> remove(p)))
                        .then(Commands.literal("radius")
                                .requires(s -> s.getSender().hasPermission(Permissions.REMOVE_ANY))
                                .then(Commands.argument("blocks", IntegerArgumentType.integer(1, 128))
                                        .executes(player((p, ctx) ->
                                                removeRadius(p, IntegerArgumentType.getInteger(ctx, "blocks")))))))
                .then(Commands.literal("info").executes(player((p, ctx) -> info(p))))
                .then(Commands.literal("edit").executes(player((p, ctx) -> {
                    Frame frame = looked(p);
                    if (frame != null) {
                        editDialog.open(p, frame);
                    }
                })))
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource().getSender(), null))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .requires(s -> s.getSender().hasPermission(Permissions.ADMIN))
                                .suggests((ctx, b) -> {
                                    Bukkit.getOnlinePlayers().forEach(p -> b.suggest(p.getName()));
                                    return b.buildFuture();
                                })
                                .executes(ctx -> list(ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(Commands.literal("rotate")
                        .executes(player((p, ctx) -> editLooked(p, (f, e) -> e.withRotation(f.rotation() + 1))))
                        .then(Commands.argument("degrees", IntegerArgumentType.integer(0, 270))
                                .suggests((ctx, b) -> {
                                    List.of("0", "90", "180", "270").forEach(b::suggest);
                                    return b.buildFuture();
                                })
                                .executes(player((p, ctx) -> {
                                    int degrees = IntegerArgumentType.getInteger(ctx, "degrees");
                                    editLooked(p, (f, e) -> e.withRotation(Math.round(degrees / 90f)));
                                }))))
                .then(Commands.literal("fit")
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    for (FitMode m : FitMode.values()) {
                                        b.suggest(m.name().toLowerCase(Locale.ROOT));
                                    }
                                    return b.buildFuture();
                                })
                                .executes(player((p, ctx) -> {
                                    FitMode mode;
                                    try {
                                        mode = FitMode.parse(StringArgumentType.getString(ctx, "mode"));
                                    } catch (IllegalArgumentException e) {
                                        msg().send(p, "fit.unknown");
                                        return;
                                    }
                                    editLooked(p, (f, e) -> e.withFit(mode));
                                }))))
                .then(Commands.literal("resize")
                        .then(Commands.argument("size", StringArgumentType.word())
                                .executes(player((p, ctx) -> {
                                    float[] size = FrameService.parseSize(StringArgumentType.getString(ctx, "size"));
                                    if (size == null) {
                                        msg().send(p, "size.invalid");
                                        return;
                                    }
                                    editLooked(p, (f, e) -> e.withSize(size[0], size[1]));
                                }))))
                .then(Commands.literal("move")
                        .then(Commands.argument("direction", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    List.of("up", "down", "left", "right").forEach(b::suggest);
                                    return b.buildFuture();
                                })
                                .executes(player((p, ctx) -> move(p, StringArgumentType.getString(ctx, "direction"),
                                        1)))
                                .then(Commands.argument("blocks", DoubleArgumentType.doubleArg(0.0625, 64))
                                        .executes(player((p, ctx) -> move(p,
                                                StringArgumentType.getString(ctx, "direction"),
                                                DoubleArgumentType.getDouble(ctx, "blocks")))))))
                .then(Commands.literal("light")
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    b.suggest("world");
                                    b.suggest("bright");
                                    return b.buildFuture();
                                })
                                .executes(player((p, ctx) -> {
                                    String mode = StringArgumentType.getString(ctx, "mode").toLowerCase(Locale.ROOT);
                                    if (!mode.equals("world") && !mode.equals("bright")) {
                                        msg().send(p, "light.unknown");
                                        return;
                                    }
                                    editLooked(p, (f, e) -> e.withFullBright(mode.equals("bright")));
                                }))))
                .then(Commands.literal("filter")
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    for (TextureFilter f : TextureFilter.values()) {
                                        b.suggest(f.name().toLowerCase(Locale.ROOT));
                                    }
                                    return b.buildFuture();
                                })
                                .executes(player((p, ctx) -> {
                                    TextureFilter filter;
                                    try {
                                        filter = TextureFilter.parse(StringArgumentType.getString(ctx, "mode"));
                                    } catch (IllegalArgumentException e) {
                                        msg().send(p, "filter.unknown");
                                        return;
                                    }
                                    editLooked(p, (f, e) -> e.withFilter(filter));
                                }))))
                .then(Commands.literal("set")
                        .then(Commands.argument("media", StringArgumentType.greedyString())
                                .suggests(mediaSuggestions())
                                .executes(player((p, ctx) -> setMedia(p, StringArgumentType.getString(ctx, "media"))))))
                .then(Commands.literal("library")
                        .executes(ctx -> library(ctx.getSource().getSender(), ""))
                        .then(Commands.literal("rename")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests(mediaSuggestions())
                                        .then(Commands.argument("new", StringArgumentType.word())
                                                .executes(player((p, ctx) -> rename(p,
                                                        StringArgumentType.getString(ctx, "name"),
                                                        StringArgumentType.getString(ctx, "new")))))))
                        .then(Commands.literal("delete")
                                .requires(s -> s.getSender().hasPermission(Permissions.ADMIN))
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests(mediaSuggestions())
                                        .executes(ctx -> delete(ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "name")))))
                        .then(Commands.literal("search")
                                .then(Commands.argument("query", StringArgumentType.word())
                                        .executes(ctx -> library(ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "query"))))))
                .then(Commands.literal("upload")
                        .requires(s -> s.getSender().hasPermission(Permissions.UPLOAD))
                        .executes(player((p, ctx) -> upload(p))))
                .then(Commands.literal("debug")
                        .requires(s -> s.getSender().hasPermission(Permissions.ADMIN))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    Bukkit.getOnlinePlayers().forEach(p -> b.suggest(p.getName()));
                                    return b.buildFuture();
                                })
                                .executes(ctx -> debug(ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(Commands.literal("reload")
                        .requires(s -> s.getSender().hasPermission(Permissions.ADMIN))
                        .executes(ctx -> {
                            plugin.reload();
                            msg().send(ctx.getSource().getSender(), "reload.done");
                            return Command.SINGLE_SUCCESS;
                        }));
        return root.build();
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface PlayerAction {
        void run(Player player, CommandContext<CommandSourceStack> ctx);
    }

    private Command<CommandSourceStack> player(PlayerAction action) {
        return ctx -> {
            if (!(ctx.getSource().getExecutor() instanceof Player player)) {
                msg().send(ctx.getSource().getSender(), "players-only");
                return 0;
            }
            action.run(player, ctx);
            return Command.SINGLE_SUCCESS;
        };
    }

    private SuggestionProvider<CommandSourceStack> mediaSuggestions() {
        return (ctx, builder) -> {
            String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
            library.names().stream().filter(n -> n.startsWith(remaining)).sorted().limit(50)
                    .forEach(builder::suggest);
            return builder.buildFuture();
        };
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

    private int help(CommandSender sender) {
        msg().send(sender, "help");
        return Command.SINGLE_SUCCESS;
    }

    // ---- place --------------------------------------------------------------------------------------------------

    private void place(Player player, CommandContext<CommandSourceStack> ctx) {
        String input = StringArgumentType.getString(ctx, "media").trim();
        float[] size = null;
        int space = input.lastIndexOf(' ');
        if (space > 0) {
            float[] parsed = FrameService.parseSize(input.substring(space + 1));
            if (parsed != null) {
                size = parsed;
                input = input.substring(0, space).trim();
            }
        }
        FrameService.Target target = wand.selection(player);
        boolean fromWand = target != null;
        if (target == null) {
            if (wand.hasSelection(player)) {
                msg().send(player, "wand.incomplete");
                return;
            }
            target = service.targetFace(player);
            if (target == null) {
                msg().send(player, "place.no-target");
                return;
            }
            if (size != null) {
                target = new FrameService.Target(target.world(), target.x(), target.y(), target.z(), target.facing(),
                        target.rotation(), size);
            }
        }
        FrameService.Target finalTarget = target;
        String ref = input;
        if (!library.isKnown(ref)) {
            msg().send(player, "place.loading");
        }
        service.withMedia(player, ref, media -> {
            FrameService.Result result = service.place(player, finalTarget, media);
            if (result.ok() && fromWand) {
                wand.clear(player);
            }
            report(player, result);
        }, error -> msg().send(player, "media.failed", Messages.arg("reason", error)));
    }

    // ---- looked-at frame edits ----------------------------------------------------------------------------------

    private Frame looked(Player player) {
        Frame frame = service.lookedAt(player);
        if (frame == null) {
            msg().send(player, "frame.none");
        }
        return frame;
    }

    private void editLooked(Player player, BiConsumerEdit change) {
        Frame frame = looked(player);
        if (frame == null) {
            return;
        }
        report(player, service.edit(player, frame, change.apply(frame, FrameService.Edit.of(frame))));
    }

    @FunctionalInterface
    private interface BiConsumerEdit {
        FrameService.Edit apply(Frame frame, FrameService.Edit edit);
    }

    private void move(Player player, String direction, double blocks) {
        float amount = (float) blocks;
        float du = 0;
        float dv = 0;
        switch (direction.toLowerCase(Locale.ROOT)) {
            case "up" -> dv = amount;
            case "down" -> dv = -amount;
            case "left" -> du = -amount;
            case "right" -> du = amount;
            default -> {
                msg().send(player, "move.unknown");
                return;
            }
        }
        float fu = du;
        float fv = dv;
        editLooked(player, (f, e) -> e.withOffset(f.offsetU() + fu, f.offsetV() + fv));
    }

    private void setMedia(Player player, String ref) {
        Frame frame = looked(player);
        if (frame == null) {
            return;
        }
        if (!library.isKnown(ref)) {
            msg().send(player, "place.loading");
        }
        service.withMedia(player, ref.trim(),
                media -> report(player, service.edit(player, frame, FrameService.Edit.of(frame).withMedia(media))),
                error -> msg().send(player, "media.failed", Messages.arg("reason", error)));
    }

    private void remove(Player player) {
        Frame frame = looked(player);
        if (frame != null) {
            report(player, service.remove(player, frame));
        }
    }

    private void removeRadius(Player player, int radius) {
        var loc = player.getLocation();
        List<Frame> near = frames.near(ViewTracker.worldKey(player.getWorld()),
                new dev.xcrafttm.xcframe.common.geometry.Vec3(loc.getX(), loc.getY(), loc.getZ()), radius);
        near.forEach(service::removeUnchecked);
        msg().send(player, "remove.radius", Messages.arg("count", near.size()), Messages.arg("radius", radius));
    }

    // ---- info and lists -----------------------------------------------------------------------------------------

    private void info(Player player) {
        Frame frame = looked(player);
        if (frame == null) {
            return;
        }
        MediaInfo media = library.byHash(frame.mediaHash());
        msg().send(player, "info.frame",
                Messages.arg("name", media == null ? "?" : media.name()),
                Messages.arg("pixels", media == null ? "?" : media.width() + " × " + media.height()),
                Messages.arg("type", media == null ? "?" : media.type().name()),
                Messages.arg("frames", media == null ? 1 : media.frameCount()),
                Messages.arg("size", FrameService.fmt(frame.width()) + " × " + FrameService.fmt(frame.height())),
                Messages.arg("fit", frame.fit().name().toLowerCase(Locale.ROOT)),
                Messages.arg("rotation", frame.rotation() * 90),
                Messages.arg("owner", frame.ownerName()),
                Messages.arg("placed", DATE.format(Instant.ofEpochMilli(frame.created()))),
                Messages.arg("uploader", media == null || media.uploaderName() == null ? "?" : media.uploaderName()),
                Messages.arg("source", media == null ? "?" : media.source()),
                Messages.arg("hash", frame.mediaHash().substring(0, 12)));
    }

    private int list(CommandSender sender, String playerName) {
        UUID owner;
        String shownName;
        if (playerName == null) {
            if (!(sender instanceof Player player)) {
                msg().send(sender, "players-only");
                return 0;
            }
            owner = player.getUniqueId();
            shownName = player.getName();
        } else {
            OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(playerName);
            if (target == null) {
                msg().send(sender, "player.unknown", Messages.arg("player", playerName));
                return 0;
            }
            owner = target.getUniqueId();
            shownName = target.getName() == null ? playerName : target.getName();
        }
        List<Frame> owned = new ArrayList<>(frames.ownedBy(owner));
        owned.sort(Comparator.comparingLong(Frame::created).reversed());
        int max = sender instanceof Player p ? Limits.resolve(p, plugin.config().limits()).maxFrames() : 0;
        msg().send(sender, "list.header", Messages.arg("player", shownName), Messages.arg("count", owned.size()),
                Messages.arg("max", max == Integer.MAX_VALUE || playerName != null ? "∞" : max));
        int i = 1;
        for (Frame f : owned) {
            MediaInfo media = library.byHash(f.mediaHash());
            String tp = "/execute in " + f.world() + " run tp @s " + f.x() + " " + (f.y() + 1) + " " + f.z();
            Component line = msg().component("list.entry",
                    Messages.arg("index", i++),
                    Messages.arg("name", media == null ? "?" : media.name()),
                    Messages.arg("world", f.world().replace("minecraft:", "")),
                    Messages.arg("x", f.x()), Messages.arg("y", f.y()), Messages.arg("z", f.z()),
                    Messages.arg("size", FrameService.fmt(f.width()) + " × " + FrameService.fmt(f.height())));
            if (sender.hasPermission("minecraft.command.teleport")) {
                line = line.clickEvent(ClickEvent.suggestCommand(tp))
                        .hoverEvent(HoverEvent.showText(msg().component("list.hover")));
            }
            sender.sendMessage(line);
        }
        return Command.SINGLE_SUCCESS;
    }

    private int library(CommandSender sender, String query) {
        List<MediaInfo> entries = library.list(query, 30);
        msg().send(sender, "library.header", Messages.arg("count", library.size()), Messages.arg("shown", entries.size()));
        for (MediaInfo m : entries) {
            Component line = msg().component("library.entry",
                    Messages.arg("name", m.name()),
                    Messages.arg("type", m.type().name()),
                    Messages.arg("pixels", m.width() + " × " + m.height()),
                    Messages.arg("uploader", m.uploaderName() == null ? "?" : m.uploaderName()))
                    .clickEvent(ClickEvent.suggestCommand("/xcf place " + m.name()))
                    .hoverEvent(HoverEvent.showText(msg().component("library.hover")));
            sender.sendMessage(line);
        }
        return Command.SINGLE_SUCCESS;
    }

    private void rename(Player player, String name, String newName) {
        MediaInfo media = library.find(name);
        if (media == null) {
            msg().send(player, "media.unknown-chat");
            return;
        }
        boolean mayRename = player.hasPermission(Permissions.ADMIN)
                || player.getUniqueId().equals(media.uploader());
        if (!mayRename) {
            msg().send(player, "no-permission");
            return;
        }
        if (!library.rename(media, newName)) {
            msg().send(player, "library.bad-name");
            return;
        }
        msg().send(player, "library.renamed", Messages.arg("old", media.name()),
                Messages.arg("name", newName.toLowerCase(Locale.ROOT)));
    }

    private int delete(CommandSender sender, String name) {
        MediaInfo media = library.find(name);
        if (media == null) {
            msg().send(sender, "media.unknown-chat");
            return 0;
        }
        if (frames.isMediaUsed(media.hash())) {
            msg().send(sender, "library.in-use", Messages.arg("name", media.name()));
            return 0;
        }
        library.delete(media);
        msg().send(sender, "library.deleted", Messages.arg("name", media.name()));
        return Command.SINGLE_SUCCESS;
    }

    /** Support output: what the server knows about a player's client. */
    private int debug(CommandSender sender, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            msg().send(sender, "player.unknown", Messages.arg("player", name));
            return 0;
        }
        var session = plugin.sessions().get(target);
        long channels = target.getListeningPluginChannels().stream()
                .filter(c -> c.startsWith(dev.xcrafttm.xcframe.common.XCFrameConstants.NAMESPACE + ":")).count();
        sender.sendMessage(Component.text("XCFrame debug " + target.getName() + ": state="
                + (session == null ? "none" : session.state()) + ", mod=" + (session == null ? "" : session.modVersion())
                + ", xcframe channels the client listens on=" + channels + ", visible frames="
                + (session == null ? 0 : session.visible().size()) + ", world=" + (session == null ? "" : session.world())));
        return Command.SINGLE_SUCCESS;
    }

    private void upload(Player player) {
        if (plugin.web() == null) {
            msg().send(player, "upload.web-off");
            return;
        }
        var session = plugin.sessions().get(player);
        if (session != null && !session.tryUpload(plugin.config().uploadsPerMinute())) {
            msg().send(player, "upload.rate-limit-chat");
            return;
        }
        long max = Math.min(plugin.config().maxFileBytes(),
                Limits.resolve(player, plugin.config().limits()).maxFileBytes());
        String link = plugin.web().createLink(player, max);
        player.sendMessage(msg().component("upload.link", Messages.arg("minutes", plugin.config().tokenMinutes()))
                .clickEvent(ClickEvent.openUrl(link))
                .hoverEvent(HoverEvent.showText(Component.text(link))));
    }
}
