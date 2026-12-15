package dev.xcrafttm.xcframe.fabric.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadResultPacket;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import dev.xcrafttm.xcframe.fabric.media.MediaTexture;
import dev.xcrafttm.xcframe.fabric.upload.ClientUploads;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Pick a local image (system dialog or typed path), preview it, upload it in chunks with a progress bar. If opened
 * from the editor, {@code onUploaded} receives the new library name.
 */
public final class UploadScreen extends XCScreen {

    private static final Identifier PREVIEW = Identifier.fromNamespaceAndPath("xcframe", "upload_preview");
    private static final int PREVIEW_SIZE = 104;

    private final @Nullable Consumer<String> onUploaded;
    private XCWidgets.StyledEditBox path;
    private XCWidgets.FlatButton browse;
    private XCWidgets.FlatButton upload;
    private @Nullable byte[] fileData;
    private String fileName = "";
    private int previewWidth;
    private int previewHeight;
    private boolean hasPreview;
    private @Nullable MediaTexture previewTexture;
    private Component status = Component.empty();
    private int statusColor = LAVENDER;
    private ClientUploads.@Nullable Upload running;
    private @Nullable String uploadedName;
    private int loadToken;

    public UploadScreen(@Nullable Screen parent, @Nullable Consumer<String> onUploaded) {
        super(Component.translatable("xcframe.upload.title"), parent, 280, 260);
        this.onUploaded = onUploaded;
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = contentWidth();
        String old = path == null ? "" : path.getValue();
        path = addRenderableWidget(new XCWidgets.StyledEditBox(font, x, panelY + 40, w - 76, 20,
                Component.translatable("xcframe.upload.path"), true));
        path.setMaxLength(1024);
        path.setHint(Component.translatable("xcframe.upload.path_hint"));
        path.setValue(old);
        path.setResponder(value -> fileData = null);
        browse = addRenderableWidget(new XCWidgets.FlatButton(font, x + w - 72, panelY + 40, 72, 20,
                Component.translatable("xcframe.upload.browse"), XCWidgets.Tone.AQUA, PixelIcons::gallery,
                this::browse));
        addRenderableWidget(new XCWidgets.FlatButton(font, x, panelY + 65, 84, 20,
                Component.translatable("xcframe.upload.load"), XCWidgets.Tone.GOLD, null, this::loadFile));

        int bottom = panelY + panelHeight - 30;
        upload = addRenderableWidget(new XCWidgets.FlatButton(font, x, bottom, 108, 20,
                Component.translatable("xcframe.upload.send"), XCWidgets.Tone.GREEN, PixelIcons::upload, this::send));
        addRenderableWidget(new XCWidgets.FlatButton(font, x + w - 78, bottom, 78, 20,
                Component.translatable("xcframe.close"), XCWidgets.Tone.SLATE, PixelIcons::cross, this::onClose));
        updateButtons();
        XCFrameClient mod = XCFrameClient.get();
        if (!mod.uploads().allowed()) {
            setStatus(Component.translatable("xcframe.upload.not_allowed"), RED);
        }
    }

    private void updateButtons() {
        boolean busy = running != null && !running.finished();
        upload.active = fileData != null && !busy && XCFrameClient.get().uploads().allowed();
        browse.active = !busy;
    }

    private void setStatus(Component text, int color) {
        status = text;
        statusColor = color;
    }

    private void browse() {
        if (!FileDialog.open(chosen -> {
            if (chosen != null && minecraft != null && minecraft.gui.screen() == this) {
                path.setValue(chosen);
                loadFile();
            }
        })) {
            setStatus(Component.translatable("xcframe.upload.no_dialog"), GOLD);
        }
    }

    private void loadFile() {
        String text = path.getValue().trim();
        if (text.startsWith("\"") && text.endsWith("\"") && text.length() > 1) {
            text = text.substring(1, text.length() - 1);
        }
        if (text.isEmpty()) {
            return;
        }
        Path file;
        try {
            file = Path.of(text);
        } catch (InvalidPathException e) {
            fileData = null;
            hasPreview = false;
            setStatus(Component.translatable("xcframe.upload.cannot_read", e.getMessage()), RED);
            updateButtons();
            return;
        }
        long max = XCFrameClient.get().uploads().maxBytes();
        int token = ++loadToken;
        setStatus(Component.translatable("xcframe.upload.reading"), LIGHT_AQUA);
        CompletableFuture.supplyAsync(() -> {
            try {
                long size = Files.size(file);
                if (max > 0 && size > max) {
                    throw new IOException(Component.translatable("xcframe.upload.too_big", max / 1024 / 1024)
                            .getString());
                }
                byte[] data = Files.readAllBytes(file);
                Path namePart = file.getFileName();
                String name = namePart == null ? "upload" : namePart.toString();
                try {
                    MediaDecoder.Preview preview = MediaDecoder.decodePreview(data, 8192);
                    int[] scaled = fitPreview(preview);
                    return new Loaded(data, name, preview, scaled);
                } catch (IOException e) {
                    if (isWebpHeader(data)) {
                        return new Loaded(data, name, null, null);
                    }
                    throw e;
                }
            } catch (IOException e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        }).whenComplete((loaded, error) -> minecraft.execute(() -> {
            if (token != loadToken || minecraft.gui.screen() != this) {
                return;
            }
            if (error != null) {
                fileData = null;
                hasPreview = false;
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                setStatus(Component.translatable("xcframe.upload.cannot_read", String.valueOf(cause.getMessage())),
                        RED);
            } else {
                fileData = loaded.data();
                fileName = loaded.name();
                if (loaded.preview() != null && loaded.size() != null) {
                    showPreview(loaded.preview(), loaded.size());
                    setStatus(Component.translatable("xcframe.upload.ready", fileName,
                                    loaded.preview().width() + "×" + loaded.preview().height(),
                                    loaded.preview().frameCount(),
                                    String.format(Locale.ROOT, "%.1f", fileData.length / 1024.0 / 1024.0)),
                            GREEN);
                } else {
                    hasPreview = false;
                    setStatus(Component.translatable("xcframe.upload.ready_no_preview", fileName,
                                    String.format(Locale.ROOT, "%.1f", fileData.length / 1024.0 / 1024.0)),
                            GREEN);
                }
            }
            updateButtons();
        }));
    }

    private static boolean isWebpHeader(byte[] data) {
        return data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
    }

    private record Loaded(byte[] data, String name, MediaDecoder.@Nullable Preview preview, int @Nullable [] size) {
    }

    private static int[] fitPreview(MediaDecoder.Preview media) {
        double scale = Math.min(1.0, (double) PREVIEW_SIZE * 2 / Math.max(media.width(), media.height()));
        return new int[]{Math.max(1, (int) (media.width() * scale)), Math.max(1, (int) (media.height() * scale))};
    }

    private void showPreview(MediaDecoder.Preview media, int[] size) {
        int w = size[0];
        int h = size[1];
        int[] src = media.firstFrame();
        int[] dst = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = (int) ((long) y * media.height() / h);
            for (int x = 0; x < w; x++) {
                dst[y * w + x] = src[sy * media.width() + (int) ((long) x * media.width() / w)];
            }
        }
        List<NativeImage> mips = MediaTexture.buildMips(dst, w, h);
        releasePreview();
        previewTexture = new MediaTexture("XCFrame upload preview", mips);
        previewTexture.register(minecraft.getTextureManager(), PREVIEW);
        previewWidth = w;
        previewHeight = h;
        hasPreview = true;
    }

    private void releasePreview() {
        if (hasPreview && minecraft != null) {
            minecraft.getTextureManager().release(PREVIEW);
            hasPreview = false;
        }
        if (previewTexture != null) {
            previewTexture.close();
            previewTexture = null;
        }
    }

    private void send() {
        if (fileData == null) {
            return;
        }
        ClientUploads.Upload started = XCFrameClient.get().uploads().start(fileName, fileData, this::onResult);
        if (started == null) {
            setStatus(Component.translatable("xcframe.upload.busy"), GOLD);
            return;
        }
        running = started;
        setStatus(Component.translatable("xcframe.upload.sending"), LIGHT_AQUA);
        updateButtons();
    }

    private void onResult(UploadResultPacket result) {
        if (result.ok()) {
            uploadedName = result.name();
            setStatus(Component.literal(result.message()), GREEN);
            if (onUploaded != null) {
                onUploaded.accept(result.name());
            }
        } else {
            setStatus(Component.literal(result.message()), RED);
        }
        updateButtons();
    }

    @Override
    protected void renderContent(GuiGraphicsExtractor graphics) {
        int x = left();
        int w = contentWidth();
        label(graphics, Component.translatable("xcframe.upload.file"), x, panelY + 28, LAVENDER);
        int previewTop = panelY + 92;
        if (hasPreview) {
            double scale = Math.min(1.0, (double) PREVIEW_SIZE / Math.max(previewWidth, previewHeight));
            int pw = (int) (previewWidth * scale);
            int ph = (int) (previewHeight * scale);
            graphics.outline(x - 1, previewTop - 1, pw + 2, ph + 2, AQUA);
            graphics.blit(PREVIEW, x, previewTop, x + pw, previewTop + ph, 0, 1, 0, 1);
        }
        int textY = previewTop + PREVIEW_SIZE + 6;
        graphics.textWithWordWrap(font, status, x, textY, w, statusColor, true);
        if (running != null && !running.finished()) {
            int barY = textY + 20;
            graphics.fill(x, barY, x + w, barY + 6, 0xFF122334);
            graphics.fill(x, barY, x + (int) (w * running.progress()), barY + 6, AQUA);
            graphics.outline(x, barY, w, 6, XCWidgets.BORDER_DARK);
        } else if (uploadedName != null && onUploaded == null) {
            label(graphics, Component.translatable("xcframe.upload.place_hint", uploadedName), x, textY + 18, GOLD);
        }
        divider(graphics, panelY + panelHeight - 36);
    }

    @Override
    public void removed() {
        loadToken++;
        releasePreview();
    }
}
