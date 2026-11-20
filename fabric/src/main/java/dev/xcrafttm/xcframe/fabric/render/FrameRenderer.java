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
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import dev.xcrafttm.xcframe.fabric.state.ServerInfo;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Draws every known frame as one textured quad just in front of its wall, submitted through Fabric's
 * {@code COLLECT_SUBMITS} hook so it goes through vanilla's (and Sodium/Iris-compatible) feature rendering.
 */
public final class FrameRenderer {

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

    public FrameRenderer(FrameStore store, MediaManager media, ServerInfo server, ClientConfig config) {
        this.store = store;
        this.media = media;
        this.server = server;
        this.config = config;
    }

    public void preview(@Nullable Preview value) {
        this.preview = value;
    }

    public void render(LevelRenderContext context) {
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

    private void draw(LevelRenderContext context, ClientLevel level, FrameStore.Entry entry, Vec3 cam,
                      Frustum frustum, double maxDistance, long serverTime) {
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
            return;
        }
        int index = m.frameCount() > 1 ? DecodedMedia.frameAt(m.delays(), serverTime - data.animStart()) : 0;
        Identifier texture = m.frame(index);
        RenderType type = m.translucent() ? RenderTypes.entityTranslucent(texture) : RenderTypes.entityCutout(texture);

        FitLayout layout = FitLayout.of(data.fitMode(), data.width(), data.height(), data.mediaWidth(),
                data.mediaHeight());
        double u0 = layout.quadU0() * data.width();
        double u1 = layout.quadU1() * data.width();
        double v0 = layout.quadV0() * data.height();
        double v1 = layout.quadV1() * data.height();
        Vec3 bl = g.point(u0, v0).subtract(cam);
        Vec3 br = g.point(u1, v0).subtract(cam);
        Vec3 tr = g.point(u1, v1).subtract(cam);
        Vec3 tl = g.point(u0, v1).subtract(cam);
        boolean bright = config.fullBright || data.fullBright();
        int lightBl = bright ? LightCoordsUtil.FULL_BRIGHT : light(level, g, u0, v0);
        int lightBr = bright ? LightCoordsUtil.FULL_BRIGHT : light(level, g, u1, v0);
        int lightTr = bright ? LightCoordsUtil.FULL_BRIGHT : light(level, g, u1, v1);
        int lightTl = bright ? LightCoordsUtil.FULL_BRIGHT : light(level, g, u0, v1);
        float nx = (float) g.normal().x();
        float ny = (float) g.normal().y();
        float nz = (float) g.normal().z();
        float tu0 = (float) layout.texU0();
        float tu1 = (float) layout.texU1();
        float tv0 = (float) layout.texV0();
        float tv1 = (float) layout.texV1();

        PoseStack poseStack = context.poseStack();
        context.submitNodeCollector().submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            vertex(pose, buffer, bl, tu0, tv1, lightBl, nx, ny, nz);
            vertex(pose, buffer, br, tu1, tv1, lightBr, nx, ny, nz);
            vertex(pose, buffer, tr, tu1, tv0, lightTr, nx, ny, nz);
            vertex(pose, buffer, tl, tu0, tv0, lightTl, nx, ny, nz);
        });
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, float u, float v, int light,
                               float nx, float ny, float nz) {
        buffer.addVertex(pose, (float) p.x(), (float) p.y(), (float) p.z())
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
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
