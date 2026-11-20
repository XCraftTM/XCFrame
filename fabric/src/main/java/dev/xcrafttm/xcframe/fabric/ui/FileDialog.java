package dev.xcrafttm.xcframe.fabric.ui;

import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

/**
 * The system "open file" dialog through SDL3 (Minecraft 26.x runs on SDL3; LWJGL's tinyfd is no longer shipped).
 * SDL shows the dialog asynchronously and calls back, possibly from another thread; the result is handed to the
 * render thread. All native memory lives until that callback.
 */
final class FileDialog {

    private static @Nullable SDL_DialogFileCallback pending;

    private FileDialog() {
    }

    /** Opens the dialog. {@code result} gets the chosen path, or null on cancel or error. */
    static boolean open(Consumer<@Nullable String> result) {
        if (pending != null) {
            return false;
        }
        SDL_DialogFileFilter.Buffer filters;
        ByteBuffer name;
        ByteBuffer pattern;
        try {
            filters = SDL_DialogFileFilter.calloc(1);
            name = MemoryUtil.memUTF8("Images");
            pattern = MemoryUtil.memUTF8("png;jpg;jpeg;gif;bmp;webp");
            filters.get(0).name(name).pattern(pattern);
        } catch (Throwable e) {
            XCFrameClient.LOGGER.warn("File dialog unavailable: {}", e.toString());
            return false;
        }
        SDL_DialogFileCallback[] self = new SDL_DialogFileCallback[1];
        self[0] = SDL_DialogFileCallback.create((userdata, fileList, filter) -> {
            String path = null;
            if (fileList != 0) {
                long first = MemoryUtil.memGetAddress(fileList);
                if (first != 0) {
                    path = MemoryUtil.memUTF8(first);
                }
            }
            String chosen = path;
            Minecraft.getInstance().execute(() -> {
                result.accept(chosen);
                filters.free();
                MemoryUtil.memFree(name);
                MemoryUtil.memFree(pattern);
                self[0].free();
                pending = null;
            });
        });
        pending = self[0];
        try {
            // No parent window: passing Minecraft's handle would assume it is an SDL_Window.
            SDLDialog.SDL_ShowOpenFileDialog(self[0], 0L, 0L, filters, (CharSequence) null, false);
            return true;
        } catch (Throwable e) {
            XCFrameClient.LOGGER.warn("File dialog failed: {}", e.toString());
            filters.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
            self[0].free();
            pending = null;
            return false;
        }
    }
}
