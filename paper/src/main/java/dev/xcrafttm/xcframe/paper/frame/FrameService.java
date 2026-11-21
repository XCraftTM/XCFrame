package dev.xcrafttm.xcframe.paper.frame;

import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.config.Limits;
import dev.xcrafttm.xcframe.paper.config.Permissions;
import dev.xcrafttm.xcframe.paper.config.PluginConfig;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.media.UrlFetcher;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.jspecify.annotations.Nullable;

/**
 * Placing, changing and removing frames, with every permission and limit check in one place. Commands, the wand and
 * the mod's editor all go through here. Results are reported as message keys so each caller can show them its way.
 */
public final class FrameService {

    /** Largest distance a frame may be moved away from its anchor block. */
    public static final float MAX_OFFSET = 64;

    private final XCFramePlugin plugin;
    private final FrameManager frames;
    private final MediaLibrary library;
    private final ViewTracker tracker;

    public FrameService(XCFramePlugin plugin, FrameManager frames, MediaLibrary library, ViewTracker tracker) {
        this.plugin = plugin;
        this.frames = frames;
        this.library = library;
        this.tracker = tracker;
    }

    /** A wall face to place on. {@code size} is fixed (wand selection) or null (from the image's aspect ratio). */
    public record Target(String world, int x, int y, int z, Facing facing, int rotation, float @Nullable [] size) {
    }

    /** Outcome: {@code key} is a message key; {@code frame} is set on success. */
    public record Result(boolean ok, String key, @Nullable Frame frame, String detail) {

        static Result ok(String key, Frame frame) {
            return new Result(true, key, frame, "");
        }

        static Result fail(String key) {
            return new Result(false, key, null, "");
        }

        static Result fail(String key, String detail) {
            return new Result(false, key, null, detail);
        }
    }

    private PluginConfig config() {
        return plugin.config();
    }

    public static Facing facing(BlockFace face) {
        return switch (face) {
            case DOWN -> Facing.DOWN;
            case UP -> Facing.UP;
            case NORTH -> Facing.NORTH;
            case SOUTH -> Facing.SOUTH;
            case WEST -> Facing.WEST;
            case EAST -> Facing.EAST;
            default -> null;
        };
    }

    /** 0 = north, 1 = east, 2 = south, 3 = west. */
    public static int horizontalIndex(Player player) {
        float yaw = player.getLocation().getYaw();
        int index = Math.floorMod(Math.round(yaw / 90f), 4); // 0 = south in Minecraft yaw
        return switch (index) {
            case 0 -> 2;
            case 1 -> 3;
            case 2 -> 0;
            default -> 1;
        };
    }

    /** The block face the player looks at, or null. */
    public @Nullable Target targetFace(Player player) {
        RayTraceResult hit = player.rayTraceBlocks(config().reach(), FluidCollisionMode.NEVER);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) {
            return null;
        }
        Facing facing = facing(hit.getHitBlockFace());
        if (facing == null) {
            return null;
        }
        Block block = hit.getHitBlock();
        int rotation = FrameGeometry.rotationForPlayer(facing, horizontalIndex(player));
        return new Target(ViewTracker.worldKey(block.getWorld()), block.getX(), block.getY(), block.getZ(), facing,
                rotation, null);
    }

    /** The frame the player looks at (closer than any block in the way), or null. */
    public @Nullable Frame lookedAt(Player player) {
        Location eye = player.getEyeLocation();
        org.bukkit.util.Vector dir = eye.getDirection();
        double max = config().reach();
        RayTraceResult hit = player.rayTraceBlocks(max, FluidCollisionMode.NEVER);
        if (hit != null) {
            max = hit.getHitPosition().distance(eye.toVector()) + 0.05;
        }
        return frames.raycast(ViewTracker.worldKey(eye.getWorld()), new Vec3(eye.getX(), eye.getY(), eye.getZ()),
                new Vec3(dir.getX(), dir.getY(), dir.getZ()), max);
    }

    /** Library entry by name or hash, or an import from a URL (with the URL permission). */
    public CompletableFuture<MediaInfo> resolveMedia(Player player, String ref) {
        MediaInfo local = library.find(ref);
        if (local != null) {
            return CompletableFuture.completedFuture(local);
        }
        if (!UrlFetcher.looksLikeUrl(ref)) {
            return CompletableFuture.failedFuture(new MediaLibrary.MediaException(
                    plugin.messages().plain("media.unknown")));
        }
        if (!player.hasPermission(Permissions.PLACE_URL)) {
            return CompletableFuture.failedFuture(new MediaLibrary.MediaException(
                    plugin.messages().plain("media.no-url-permission")));
        }
        long maxBytes = Math.min(config().maxFileBytes(), Limits.resolve(player, config().limits()).maxFileBytes());
        return library.importUrl(ref, maxBytes, player.getUniqueId(), player.getName());
    }

    /** Runs {@code then} on the main thread with either the media or the failure message. */
    public void withMedia(Player player, String ref, Consumer<MediaInfo> then, Consumer<String> failed) {
        resolveMedia(player, ref).whenComplete((media, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                failed.accept(cause.getMessage() == null ? "Unknown error" : cause.getMessage());
            } else {
                then.accept(media);
            }
        }));
    }

    /** Default size from the image's aspect ratio, rounded to half blocks. */
    public float[] defaultSize(MediaInfo media) {
        float width = (float) config().defaultWidth();
        float height = Math.max(0.5f, Math.round(width * media.height() / (float) media.width() * 2) / 2f);
        return new float[]{width, height};
    }

    /** Checks limits and permissions, then places the frame (main thread). */
    public Result place(Player player, Target target, MediaInfo media) {
        if (!player.hasPermission(Permissions.PLACE)) {
            return Result.fail("no-permission");
        }
        Limits limits = Limits.resolve(player, config().limits());
        if (frames.countOwnedBy(player.getUniqueId()) >= limits.maxFrames()) {
            return Result.fail("limit.frames", Integer.toString(limits.maxFrames()));
        }
        float[] size = target.size() != null ? target.size() : defaultSize(media);
        if (size[0] > limits.maxWidth() || size[1] > limits.maxHeight()) {
            if (target.size() != null) {
                return Result.fail("limit.size", fmt(limits.maxWidth()) + " × " + fmt(limits.maxHeight()));
            }
            float scale = (float) Math.min(limits.maxWidth() / size[0], limits.maxHeight() / size[1]);
            size = new float[]{Math.max(0.5f, (float) Math.floor(size[0] * scale * 2) / 2f),
                    Math.max(0.5f, (float) Math.floor(size[1] * scale * 2) / 2f)};
        }
        long now = System.currentTimeMillis();
        Frame frame = new Frame(UUID.randomUUID(), target.world(), target.x(), target.y(), target.z(),
                target.facing(), target.rotation(), size[0], size[1], 0, 0, media.hash(), config().defaultFit(),
                false, TextureFilter.AUTO, now, player.getUniqueId(), player.getName(), now);
        frames.put(frame);
        tracker.frameChanged(null, frame);
        return Result.ok("place.done", frame);
    }

    public Result remove(Player player, Frame frame) {
        if (!FramePermissions.canRemove(player, frame)) {
            return Result.fail("no-permission");
        }
        frames.remove(frame.id());
        tracker.frameChanged(frame, null);
        return Result.ok("remove.done", frame);
    }

    /** Removes a frame without permission checks (admin radius removal). */
    public void removeUnchecked(Frame frame) {
        frames.remove(frame.id());
        tracker.frameChanged(frame, null);
    }

    /** Desired new state of a frame; the media (if changed) must already be resolved. */
    public record Edit(@Nullable MediaInfo media, float width, float height, float offsetU, float offsetV,
                       int rotation, FitMode fit, boolean fullBright, TextureFilter filter) {

        public static Edit of(Frame f) {
            return new Edit(null, f.width(), f.height(), f.offsetU(), f.offsetV(), f.rotation(), f.fit(),
                    f.fullBright(), f.filter());
        }

        public Edit withMedia(MediaInfo m) {
            return new Edit(m, width, height, offsetU, offsetV, rotation, fit, fullBright, filter);
        }

        public Edit withSize(float w, float h) {
            return new Edit(media, w, h, offsetU, offsetV, rotation, fit, fullBright, filter);
        }

        public Edit withOffset(float u, float v) {
            return new Edit(media, width, height, u, v, rotation, fit, fullBright, filter);
        }

        public Edit withRotation(int r) {
            return new Edit(media, width, height, offsetU, offsetV, r & 3, fit, fullBright, filter);
        }

        public Edit withFit(FitMode f) {
            return new Edit(media, width, height, offsetU, offsetV, rotation, f, fullBright, filter);
        }

        public Edit withFullBright(boolean b) {
            return new Edit(media, width, height, offsetU, offsetV, rotation, fit, b, filter);
        }

        public Edit withFilter(TextureFilter value) {
            return new Edit(media, width, height, offsetU, offsetV, rotation, fit, fullBright, value);
        }
    }

    /** Applies an edit after checking permission and limits again (main thread). */
    public Result edit(Player player, Frame frame, Edit edit) {
        Frame current = frames.get(frame.id());
        if (current == null) {
            return Result.fail("frame.gone");
        }
        if (!FramePermissions.canEdit(player, current)) {
            return Result.fail("no-permission");
        }
        Limits limits = Limits.resolve(player, config().limits());
        if (!(edit.width() >= 0.0625f && edit.height() >= 0.0625f && edit.width() <= 256f && edit.height() <= 256f)) {
            return Result.fail("edit.bad-size");
        }
        boolean grows = edit.width() > current.width() || edit.height() > current.height();
        if (grows && (edit.width() > limits.maxWidth() || edit.height() > limits.maxHeight())) {
            return Result.fail("limit.size", fmt(limits.maxWidth()) + " × " + fmt(limits.maxHeight()));
        }
        if (Math.abs(edit.offsetU()) > MAX_OFFSET || Math.abs(edit.offsetV()) > MAX_OFFSET) {
            return Result.fail("edit.too-far");
        }
        Frame updated = current.withSize(edit.width(), edit.height())
                .withOffset(edit.offsetU(), edit.offsetV())
                .withRotation(edit.rotation())
                .withFit(edit.fit())
                .withFullBright(edit.fullBright())
                .withFilter(edit.filter());
        if (edit.media() != null && !edit.media().hash().equals(current.mediaHash())) {
            updated = updated.withMedia(edit.media().hash(), System.currentTimeMillis());
        }
        if (updated.equals(current)) {
            return Result.ok("edit.unchanged", current);
        }
        frames.put(updated);
        tracker.frameChanged(current, updated);
        return Result.ok("edit.done", updated);
    }

    public static String fmt(double blocks) {
        if (blocks == Math.rint(blocks)) {
            return Long.toString((long) blocks);
        }
        String s = String.format(java.util.Locale.ROOT, "%.3f", blocks);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** Parses "8x4.5" (also "8×4.5"), or null. */
    public static float @Nullable [] parseSize(String text) {
        String[] parts = text.toLowerCase(java.util.Locale.ROOT).replace('×', 'x').split("x");
        if (parts.length != 2) {
            return null;
        }
        try {
            float w = Float.parseFloat(parts[0]);
            float h = Float.parseFloat(parts[1]);
            if (!(w > 0 && h > 0 && w <= 256 && h <= 256)) {
                return null;
            }
            return new float[]{w, h};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
