package dev.xcrafttm.xcframe.fabric;

import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import dev.xcrafttm.xcframe.fabric.ui.EditScreen;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Right-click on a frame opens the editor (if the server says this player may edit it) instead of using the block
 * behind it. Sneak + right-click passes through to the block.
 */
final class FrameInteraction {

    private FrameInteraction() {
    }

    static void register(XCFrameClient mod) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide()) {
                return InteractionResult.PASS;
            }
            double blockDistance = player.getEyePosition().distanceTo(hit.getLocation());
            return handle(mod, player, hand, blockDistance + 0.02);
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide()) {
                return InteractionResult.PASS;
            }
            return handle(mod, player, hand, player.blockInteractionRange());
        });
    }

    private static InteractionResult handle(XCFrameClient mod, Player player, InteractionHand hand, double reach) {
        if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || !mod.server().active()
                || !mod.config().showFrames) {
            return InteractionResult.PASS;
        }
        FrameStore.Entry entry = lookedAt(mod, player, reach);
        if (entry == null || !entry.data().editable()) {
            return InteractionResult.PASS;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.setScreen(new EditScreen(entry.data())));
        // FAIL stops the interaction here and sends nothing to the server.
        return InteractionResult.FAIL;
    }

    static FrameStore.@Nullable Entry lookedAt(XCFrameClient mod, Player player, double reach) {
        var eye = player.getEyePosition();
        var look = player.getViewVector(1f);
        FrameStore.Hit hit = mod.frames().raycast(new Vec3(eye.x, eye.y, eye.z), new Vec3(look.x, look.y, look.z),
                Math.min(reach, player.blockInteractionRange() + 1));
        return hit == null ? null : hit.entry();
    }
}
