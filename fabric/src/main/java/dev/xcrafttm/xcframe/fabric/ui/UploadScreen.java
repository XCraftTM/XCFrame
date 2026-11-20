package dev.xcrafttm.xcframe.fabric.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadResultPacket;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import dev.xcrafttm.xcframe.fabric.media.MediaTexture;
import dev.xcrafttm.xcframe.fabric.upload.ClientUploads;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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
    private static final int PREVIEW_SIZE = 120;

    private final @Nullable Consumer<String> onUploaded;
    private EditBox path;
    private Button browse;
    private Button upload;
    private @Nullable byte[] fileData;
    private String fileName = "";
    private int previewWidth;
    private int previewHeight;
    private boolean hasPreview;
    private Component status = Component.empty();
    private int statusColor = LAVENDER;
    private ClientUploads.@Nullable Upload running;
    private @Nullable String uploadedName;
    private int loadToken;

    public UploadScreen(@Nullable Screen parent, @Nullable Consumer<String> onUploaded) {
        super(Component.translatable("xcframe.upload.title"), parent, 260, 280);
        this.onUploaded = onUploaded;
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = panelWidth - 2 * PAD;
        String old = path == null ? "" : path.getValue();
        path = new EditBox(font, x, row(0) + 10, w - 74, 20, Component.translatable("xcframe.upload.path"));
        path.setMaxLength(1024);
        path.setHint(Component.translatable("xcframe.upload.path_hint"));
        path.setValue(old);
        path.setResponder(value -> fileData = null);
        addRenderableWidget(path);
        browse = addRenderableWidget(Button.builder(Component.translatable("xcframe.upload.browse"), b -> browse())
                .bounds(x + w - 70, row(0) + 10, 70, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("xcframe.upload.load"), b -> loadFile())
                .bounds(x, row(1) + 12, 80, 20).build());
        upload = addRenderableWidget(Button.builder(Component.translatable("xcframe.upload.send"), b -> send())
                .bounds(x, panelY + panelHeight - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("xcframe.close"), b -> onClose())
                .bounds(x + 106, panelY + panelHeight - 30, 80, 20).build());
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
            if (chosen != null) {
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
        Path file = Path.of(text);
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
                DecodedMedia preview = MediaDecoder.decode(data, 8192, 1000, 400_000_000L);
                int[] scaled = fitPreview(preview);
                return new Loaded(data, file.getFileName().toString(), preview, scaled);
            } catch (IOException e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        }).whenComplete((loaded, error) -> minecraft.execute(() -> {
            if (token != loadToken) {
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
                showPreview(loaded.preview(), loaded.size());
                setStatus(Component.translatable("xcframe.upload.ready", fileName,
                        loaded.preview().width() + "×" + loaded.preview().height(),
                        loaded.preview().frames().size(), String.format("%.1f", fileData.length / 1024.0 / 1024.0)),
                        GREEN);
            }
            updateButtons();
        }));
    }

    private record Loaded(byte[] data, String name, DecodedMedia preview, int[] size) {
    }

    private static int[] fitPreview(DecodedMedia media) {
        double scale = Math.min(1.0, (double) PREVIEW_SIZE * 2 / Math.max(media.width(), media.height()));
        return new int[]{Math.max(1, (int) (media.width() * scale)), Math.max(1, (int) (media.height() * scale))};
    }

    private void showPreview(DecodedMedia media, int[] size) {
        // Downscale on this thread is fine for a 240 px thumbnail.
        int w = size[0];
        int h = size[1];
        int[] src = media.frames().getFirst();
        int[] dst = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = (int) ((long) y * media.height() / h);
            for (int x = 0; x < w; x++) {
                dst[y * w + x] = src[sy * media.width() + (int) ((long) x * media.width() / w)];
            }
        }
        List<NativeImage> mips = MediaTexture.buildMips(dst, w, h);
        minecraft.getTextureManager().register(PREVIEW, new MediaTexture("XCFrame upload preview", mips));
        previewWidth = w;
        previewHeight = h;
        hasPreview = true;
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
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int x = left();
        label(graphics, Component.translatable("xcframe.upload.file"), x, row(0), LAVENDER);
        int previewTop = row(2) + 8;
        if (hasPreview) {
            double scale = Math.min(1.0, (double) PREVIEW_SIZE / Math.max(previewWidth, previewHeight));
            int w = (int) (previewWidth * scale);
            int h = (int) (previewHeight * scale);
            graphics.outline(x - 1, previewTop - 1, w + 2, h + 2, AQUA);
            graphics.blit(PREVIEW, x, previewTop, x + w, previewTop + h, 0, 1, 0, 1);
        }
        int textY = previewTop + PREVIEW_SIZE + 6;
        graphics.textWithWordWrap(font, status, x, textY, panelWidth - 2 * PAD, statusColor, true);
        if (running != null && !running.finished()) {
            int barY = textY + 22;
            int barW = panelWidth - 2 * PAD;
            graphics.fill(x, barY, x + barW, barY + 6, 0xFF12303A);
            graphics.fill(x, barY, x + (int) (barW * running.progress()), barY + 6, AQUA);
        } else if (uploadedName != null && onUploaded == null) {
            label(graphics, Component.translatable("xcframe.upload.place_hint", uploadedName), x, textY + 22, GOLD);
        }
    }

    @Override
    public void removed() {
        if (hasPreview && minecraft != null) {
            minecraft.getTextureManager().release(PREVIEW);
            hasPreview = false;
        }
    }
}
