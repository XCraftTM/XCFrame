package dev.xcrafttm.xcframe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xcrafttm.xcframe.common.geometry.FitLayout;
import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.fabric.ClientConfig;
import dev.xcrafttm.xcframe.fabric.media.MediaManager;
import dev.xcrafttm.xcframe.fabric.media.MediaTexture;
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import dev.xcrafttm.xcframe.fabric.state.ServerInfo;
//? if >=26.4 {
/*import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Draws every known frame as textured geometry just in front of its wall, submitted through Fabric's
 * {@code COLLECT_SUBMITS} hook using {@link RenderTypes#text} (the same render type vanilla's {@code MapRenderer}
 * uses, so walls never suffer directional entity darkening while still respecting world light and Sodium/Iris).
 * World-lit frames larger than one block are subdivided per block so torches and shadows illuminate them smoothly;
 * frames still downloading or failed show a lightweight translucent placeholder with a progress bar.
 */
public final class FrameRenderer {

    private static final int MAX_LIGHT_SUBDIV = 32;
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("xcframe", "placeholder_white");

    /** A frame drawn instead of a stored one while the editor previews changes. */
    public interface Preview {
        FrameStore.@Nullable Entry previewFor(FrameData frame);

        FrameStore.@Nullable Entry extra();
    }

    private final FrameStore store;
    private final MediaManager media;
    private final ServerInfo server;
    private final ClientConfig config;
    private @Nullable Preview preview;
    private boolean whiteRegistered;

    public FrameRenderer(FrameStore store, MediaManager media, ServerInfo server, ClientConfig config) {
        this.store = store;
        this.media = media;
        this.server = server;
        this.config = config;
    }

    public void preview(@Nullable Preview value) {
        this.preview = value;
    }

    private Identifier whiteTexture() {
        if (!whiteRegistered) {
            new MediaTexture("XCFrame placeholder", MediaTexture.buildMips(new int[]{0xFFFFFFFF}, 1, 1))
                    .register(Minecraft.getInstance().getTextureManager(), WHITE);
            whiteRegistered = true;
        }
        return WHITE;
    }

    //? if >=26.4 {
    /*public void render(LevelSubmitContext context) {
    *///?} else {
    public void render(LevelRenderContext context) {
    //?}
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !config.showFrames || !server.active()) {
            return;
        }
        CameraRenderState camera = context.levelState().cameraRenderState;
        Vec3 cam = new Vec3(camera.pos.x(), camera.pos.y(), camera.pos.z());
        Frustum frustum = camera.cullFrustum;
        double maxDistance = config.renderDistance;
        long serverTime = server.serverTimeMs();
        for (FrameStore.Entry stored : store.all()) {
            FrameStore.Entry entry = stored;
            if (preview != null) {
                FrameStore.Entry replaced = preview.previewFor(stored.data());
                if (replaced != null) {
                    entry = replaced;
                }
            }
            draw(context, level, entry, cam, frustum, maxDistance, serverTime);
        }
        if (preview != null && preview.extra() != null) {
            draw(context, level, preview.extra(), cam, frustum, maxDistance, serverTime);
        }
    }

    //? if >=26.4 {
    /*private void draw(LevelSubmitContext context, ClientLevel level, FrameStore.Entry entry, Vec3 cam,
                      Frustum frustum, double maxDistance, long serverTime) {
    *///?} else {
    private void draw(LevelRenderContext context, ClientLevel level, FrameStore.Entry entry, Vec3 cam,
                      Frustum frustum, double maxDistance, long serverTime) {
    //?}
        FrameData data = entry.data();
        FrameGeometry g = entry.geometry();
        Vec3 center = g.center();
        double reach = maxDistance + Math.max(data.width(), data.height()) / 2;
        if (center.distanceSquared(cam) > reach * reach) {
            return;
        }
        Vec3 a = g.point(0, 0);
        Vec3 b = g.point(data.width(), data.height());
        Vec3 c = g.point(data.width(), 0);
        Vec3 d = g.point(0, data.height());
        AABB box = new AABB(min(a.x(), b.x(), c.x(), d.x()), min(a.y(), b.y(), c.y(), d.y()),
                min(a.z(), b.z(), c.z(), d.z()), max(a.x(), b.x(), c.x(), d.x()), max(a.y(), b.y(), c.y(), d.y()),
                max(a.z(), b.z(), c.z(), d.z())).inflate(0.01);
        if (!frustum.isVisible(box)) {
            return;
        }
        // Only the front side is drawn: skip frames seen from behind early.
        if (cam.subtract(center).dot(g.normal()) <= 0) {
            return;
        }
        MediaManager.Media m = media.get(data.mediaHash());
        if (!m.drawable()) {
            drawPlaceholder(context, g, cam, m);
            return;
        }
        int index = m.frameCount() > 1 ? DecodedMedia.frameAt(m.delays(), serverTime - data.animStart()) : 0;
        int imageW = m.width() > 0 ? m.width() : data.mediaWidth();
        int imageH = m.height() > 0 ? m.height() : data.mediaHeight();
        Identifier texture = m.frame(index, data.filter().sharp(imageW, imageH));
        RenderType type = RenderTypes.text(texture);

        FitLayout layout = FitLayout.of(data.fitMode(), data.width(), data.height(), data.mediaWidth(),
                data.mediaHeight());
        double u0 = layout.quadU0() * data.width();
        double u1 = layout.quadU1() * data.width();
        double v0 = layout.quadV0() * data.height();
        double v1 = layout.quadV1() * data.height();
        float tu0 = (float) layout.texU0();
        float tu1 = (float) layout.texU1();
        float tv0 = (float) layout.texV0();
        float tv1 = (float) layout.texV1();
        boolean bright = config.fullBright || data.fullBright();

        PoseStack poseStack = context.poseStack();
        if (bright) {
            Vec3 bl = g.point(u0, v0).subtract(cam);
            Vec3 br = g.point(u1, v0).subtract(cam);
            Vec3 tr = g.point(u1, v1).subtract(cam);
            Vec3 tl = g.point(u0, v1).subtract(cam);
            context.submitNodeCollector().submitCustomGeometry(poseStack, type, (pose, buffer) -> {
                vertex(pose, buffer, bl, tu0, tv1, LightCoordsUtil.FULL_BRIGHT, -1);
                vertex(pose, buffer, br, tu1, tv1, LightCoordsUtil.FULL_BRIGHT, -1);
                vertex(pose, buffer, tr, tu1, tv0, LightCoordsUtil.FULL_BRIGHT, -1);
                vertex(pose, buffer, tl, tu0, tv0, LightCoordsUtil.FULL_BRIGHT, -1);
            });
            return;
        }

        // Subdivide world-lit frames per block so interior torches and shadows light the image smoothly.
        int cols = Math.clamp((int) Math.ceil(u1 - u0), 1, MAX_LIGHT_SUBDIV);
        int rows = Math.clamp((int) Math.ceil(v1 - v0), 1, MAX_LIGHT_SUBDIV);
        int stride = cols + 1;
        int[] lights = new int[(cols + 1) * (rows + 1)];
        Vec3[] points = new Vec3[lights.length];
        for (int r = 0; r <= rows; r++) {
            double fv = (double) r / rows;
            double v = v0 + (v1 - v0) * fv;
            for (int col = 0; col <= cols; col++) {
                double fu = (double) col / cols;
                double u = u0 + (u1 - u0) * fu;
                int idx = r * stride + col;
                points[idx] = g.point(u, v).subtract(cam);
                lights[idx] = light(level, g, u, v);
            }
        }
        context.submitNodeCollector().submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            for (int r = 0; r < rows; r++) {
                float fv0 = (float) r / rows;
                float fv1 = (float) (r + 1) / rows;
                float qv0 = tv1 + (tv0 - tv1) * fv0;
                float qv1 = tv1 + (tv0 - tv1) * fv1;
                for (int col = 0; col < cols; col++) {
                    float fu0 = (float) col / cols;
                    float fu1 = (float) (col + 1) / cols;
                    float qu0 = tu0 + (tu1 - tu0) * fu0;
                    float qu1 = tu0 + (tu1 - tu0) * fu1;
                    int bl = r * stride + col;
                    int br = bl + 1;
                    int tl = bl + stride;
                    int tr = tl + 1;
                    vertex(pose, buffer, points[bl], qu0, qv0, lights[bl], -1);
                    vertex(pose, buffer, points[br], qu1, qv0, lights[br], -1);
                    vertex(pose, buffer, points[tr], qu1, qv1, lights[tr], -1);
                    vertex(pose, buffer, points[tl], qu0, qv1, lights[tl], -1);
                }
            }
        });
    }

    /** Translucent panel + progress/error bar while media downloads, decodes, or failed to load. */
    //? if >=26.4 {
    /*private void drawPlaceholder(LevelSubmitContext context, FrameGeometry g, Vec3 cam, MediaManager.Media m) {
    *///?} else {
    private void drawPlaceholder(LevelRenderContext context, FrameGeometry g, Vec3 cam, MediaManager.Media m) {
    //?}
        boolean failed = m.state() == MediaManager.State.FAILED;
        int bgColor = failed ? 0xAA3A1014 : 0x990E1A22;
        int barColor = failed ? 0xEEFF6B6B : 0xEE2EE6D6;
        int trackColor = 0xCC12303A;
        double w = g.width();
        double h = g.height();
        Vec3 nudge = g.normal().scale(0.002);

        double barH = Math.clamp(h * 0.06, 0.04, 0.22);
        double barV0 = (h - barH) * 0.5;
        double barV1 = barV0 + barH;
        double barU0 = w * 0.12;
        double barU1 = w * 0.88;
        double fillU0 = barU0;
        double fillU1 = barU1;
        if (!failed) {
            float progress = m.progress();
            if (m.state() == MediaManager.State.DOWNLOADING && progress > 0) {
                fillU1 = barU0 + (barU1 - barU0) * Math.clamp(progress, 0f, 1f);
            } else {
                // Indeterminate gentle sweep while decoding or waiting for first chunk.
                double phase = (System.currentTimeMillis() % 1400L) / 1400.0;
                double span = (barU1 - barU0) * 0.30;
                fillU0 = barU0 + (barU1 - barU0 - span) * (0.5 - 0.5 * Math.cos(phase * Math.PI * 2.0));
                fillU1 = fillU0 + span;
            }
        }

        double fU0 = fillU0;
        double fU1 = fillU1;
        RenderType type = RenderTypes.text(whiteTexture());
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), type, (pose, buffer) -> {
            solidQuad(pose, buffer, g, cam, Vec3.ZERO, 0, 0, w, h, bgColor);
            if (!failed) {
                solidQuad(pose, buffer, g, cam, nudge, barU0, barV0, barU1, barV1, trackColor);
            }
            if (fU1 > fU0 + 1e-4) {
                solidQuad(pose, buffer, g, cam, nudge.scale(2), fU0, barV0, fU1, barV1, barColor);
            }
        });
    }

    private static void solidQuad(PoseStack.Pose pose, VertexConsumer buffer, FrameGeometry g, Vec3 cam, Vec3 offset,
                                  double u0, double v0, double u1, double v1, int color) {
        Vec3 bl = g.point(u0, v0).add(offset).subtract(cam);
        Vec3 br = g.point(u1, v0).add(offset).subtract(cam);
        Vec3 tr = g.point(u1, v1).add(offset).subtract(cam);
        Vec3 tl = g.point(u0, v1).add(offset).subtract(cam);
        vertex(pose, buffer, bl, 0, 1, LightCoordsUtil.FULL_BRIGHT, color);
        vertex(pose, buffer, br, 1, 1, LightCoordsUtil.FULL_BRIGHT, color);
        vertex(pose, buffer, tr, 1, 0, LightCoordsUtil.FULL_BRIGHT, color);
        vertex(pose, buffer, tl, 0, 0, LightCoordsUtil.FULL_BRIGHT, color);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, int light,
                               int color) {
        buffer.addVertex(pose, (float) p.x(), (float) p.y(), (float) p.z())
                .setColor(color)
                .setUv(u, v)
                .setLight(light);
    }

    /** Light of the air block just in front of a frame point (corners sit on block edges, so nudge inwards). */
    private static int light(ClientLevel level, FrameGeometry g, double u, double v) {
        double cu = Math.clamp(u, 0.01, g.width() - 0.01);
        double cv = Math.clamp(v, 0.01, g.height() - 0.01);
        Vec3 p = g.point(cu, cv).add(g.normal().scale(0.5));
        return LightCoordsUtil.getLightCoords(level, BlockPos.containing(p.x(), p.y(), p.z()));
    }

    private static double min(double a, double b, double c, double d) {
        return Math.min(Math.min(a, b), Math.min(c, d));
    }

    private static double max(double a, double b, double c, double d) {
        return Math.max(Math.max(a, b), Math.max(c, d));
    }
}
