package dev.xcrafttm.xcframe.fabric.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.packet.EditResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameEditPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.Hashes;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryListPacket;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import dev.xcrafttm.xcframe.fabric.media.MediaManager;
import dev.xcrafttm.xcframe.fabric.render.FrameRenderer;
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * WaterFrames-inspired frame editor with live world preview and automatic debounced saving: change image/URL, size
 * (with +/- steppers, aspect-fit icons and lock), lighting, rotation slider, fit mode, step size and a 3×3
 * directional move pad, or delete the frame.
 */
public final class EditScreen extends XCScreen implements FrameRenderer.Preview {

    private static final long CONTROL_AUTOSAVE_MS = 180;
    private static final long TEXT_AUTOSAVE_MS = 500;
    private static final long URL_AUTOSAVE_MS = 750;

    private enum Step {
        BLOCK(1f, "xcframe.edit.step.block"),
        HALF(0.5f, "xcframe.edit.step.half"),
        PIXEL(1f / 16f, "xcframe.edit.step.pixel");

        final float blocks;
        final String key;

        Step(float blocks, String key) {
            this.blocks = blocks;
            this.key = key;
        }
    }

    private static final int IMAGE_LABEL_Y = 27;
    private static final int IMAGE_ROW_Y = 38;
    private static final int SIZE_LABEL_Y = 63;
    private static final int SIZE_ROW_Y = 74;
    private static final int DIVIDER1_Y = 100;
    private static final int ROTATE_ROW_Y = 107;
    private static final int FIT_ROW_Y = 130;
    private static final int FILTER_ROW_Y = 153;
    private static final int STEP_ROW_Y = 176;
    private static final int STATUS_ROW_Y = 201;
    private static final int DIVIDER2_Y = 216;
    private static final int BOTTOM_ROW_Y = 222;

    private final FrameData original;
    private String savedMedia;
    private String media;
    private float width;
    private float height;
    private float offsetU;
    private float offsetV;
    private int rotation;
    private FitMode fit;
    private boolean fullBright;
    private TextureFilter filter;
    private boolean lockAspect = true;
    private Step step = Step.BLOCK;

    private boolean sizeValid = true;
    private boolean confirmDelete;
    private boolean deleting;
    private boolean saving;
    private boolean dirty;
    private boolean resyncAfterSave;
    private boolean closeAfterSave;
    private long autoSaveAt;
    private String lastSentMedia = "";
    private Component status = Component.empty();
    private int statusColor = MUTED;

    private XCWidgets.StyledEditBox mediaBox;
    private XCWidgets.StyledEditBox widthBox;
    private XCWidgets.StyledEditBox heightBox;
    private XCWidgets.StatusBadge statusBadge;
    private XCWidgets.FlatButton deleteButton;
    private XCWidgets.FlatButton saveButton;
    private boolean updatingBoxes;

    public EditScreen(FrameData frame) {
        super(Component.translatable("xcframe.edit.title"), null, 296, 253);
        this.original = frame;
        this.media = frame.mediaName().isEmpty() ? frame.mediaHash() : frame.mediaName();
        this.savedMedia = this.media;
        this.width = frame.width();
        this.height = frame.height();
        this.offsetU = frame.offsetU();
        this.offsetV = frame.offsetV();
        this.rotation = frame.rotation();
        this.fit = frame.fitMode();
        this.fullBright = frame.fullBright();
        this.filter = frame.filter();
    }

    @Override
    protected void init() {
        super.init();
        XCFrameClient.get().renderer().preview(this);
        LibraryScreen.requestKnown();
        int x = left();

        // Row 1: Media / URL box with cyan accent border + WaterFrames status/thumbnail badge.
        mediaBox = addRenderableWidget(new XCWidgets.StyledEditBox(font, x, panelY + IMAGE_ROW_Y, 248, 20,
                Component.translatable("xcframe.edit.media"), true));
        mediaBox.setMaxLength(2048);
        mediaBox.setHint(Component.translatable("xcframe.edit.media_hint"));
        mediaBox.setValue(media);
        mediaBox.moveCursorToStart(false);
        mediaBox.setResponder(this::onMediaTyped);

        statusBadge = addRenderableWidget(new XCWidgets.StatusBadge(x + 254, panelY + IMAGE_ROW_Y, 22, 20,
                Component.translatable("xcframe.edit.status")));

        // Row 2: Width & Height boxes + stacked +/- steppers + aspect-fit icons + Lock/Bright checkboxes.
        int sizeY = panelY + SIZE_ROW_Y;
        widthBox = addRenderableWidget(new XCWidgets.StyledEditBox(font, x, sizeY, 58, 20,
                Component.translatable("xcframe.edit.width"), false));
        addRenderableWidget(new XCWidgets.StepButton(x + 59, sizeY, 12, 10, true,
                Component.translatable("xcframe.edit.width"), () -> stepSize(true, 1)));
        addRenderableWidget(new XCWidgets.StepButton(x + 59, sizeY + 10, 12, 10, false,
                Component.translatable("xcframe.edit.width"), () -> stepSize(true, -1)));
        XCWidgets.IconBoxButton fitW = addRenderableWidget(new XCWidgets.IconBoxButton(x + 72, sizeY, 20, 20,
                Component.translatable("xcframe.edit.fit_width"), PixelIcons::widthFrame, 14, XCWidgets.Tone.SLATE,
                () -> matchAspect(true)));
        fitW.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.fit_width_tip")));

        heightBox = addRenderableWidget(new XCWidgets.StyledEditBox(font, x + 98, sizeY, 58, 20,
                Component.translatable("xcframe.edit.height"), false));
        addRenderableWidget(new XCWidgets.StepButton(x + 157, sizeY, 12, 10, true,
                Component.translatable("xcframe.edit.height"), () -> stepSize(false, 1)));
        addRenderableWidget(new XCWidgets.StepButton(x + 157, sizeY + 10, 12, 10, false,
                Component.translatable("xcframe.edit.height"), () -> stepSize(false, -1)));
        XCWidgets.IconBoxButton fitH = addRenderableWidget(new XCWidgets.IconBoxButton(x + 170, sizeY, 20, 20,
                Component.translatable("xcframe.edit.fit_height"), PixelIcons::heightFrame, 14, XCWidgets.Tone.SLATE,
                () -> matchAspect(false)));
        fitH.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.fit_height_tip")));

        setBoxes();
        widthBox.setResponder(v -> sizeTyped(true));
        heightBox.setResponder(v -> sizeTyped(false));

        XCWidgets.Checkbox lockBox = addRenderableWidget(new XCWidgets.Checkbox(font, x + 198, sizeY, 78, 10,
                Component.translatable("xcframe.edit.lock"), lockAspect, GREEN, v -> lockAspect = v));
        lockBox.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.lock_tip")));
        XCWidgets.Checkbox brightBox = addRenderableWidget(new XCWidgets.Checkbox(font, x + 198, sizeY + 10, 78, 10,
                Component.translatable("xcframe.edit.light.bright"), fullBright, GOLD, v -> {
                    fullBright = v;
                    scheduleAutoSave(CONTROL_AUTOSAVE_MS);
                }));
        brightBox.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.bright_tip")));

        // Row 3 (Left): Rotation slider, Fit Mode segmented bar, Move Step segmented bar.
        XCWidgets.RotationBar rotBar = addRenderableWidget(new XCWidgets.RotationBar(font, x + 20,
                panelY + ROTATE_ROW_Y, 178, 18, rotation, Component.translatable("xcframe.edit.rotation"), v -> {
                    rotation = v;
                    scheduleAutoSave(CONTROL_AUTOSAVE_MS);
                }));
        rotBar.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.rotation_tip")));

        addRenderableWidget(new XCWidgets.SegmentBar<>(font, x + 20, panelY + FIT_ROW_Y, 178, 18,
                List.of(FitMode.FIT, FitMode.FILL, FitMode.STRETCH), fit,
                m -> Component.translatable("xcframe.fit." + m.name().toLowerCase(Locale.ROOT)),
                0xFF2B607A, LIGHT_AQUA, Component.translatable("xcframe.edit.fit"), v -> {
                    fit = v;
                    scheduleAutoSave(CONTROL_AUTOSAVE_MS);
                }));

        XCWidgets.SegmentBar<TextureFilter> filterBar = addRenderableWidget(new XCWidgets.SegmentBar<>(font, x + 20,
                panelY + FILTER_ROW_Y, 178, 18, List.of(TextureFilter.AUTO, TextureFilter.SHARP, TextureFilter.SMOOTH),
                filter, f -> Component.translatable("xcframe.filter." + f.name().toLowerCase(Locale.ROOT)),
                0xFF1E5638, GREEN, Component.translatable("xcframe.edit.filter"), v -> {
                    filter = v;
                    scheduleAutoSave(CONTROL_AUTOSAVE_MS);
                }));
        filterBar.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.filter_tip")));

        addRenderableWidget(new XCWidgets.SegmentBar<>(font, x + 20, panelY + STEP_ROW_Y, 178, 18,
                List.of(Step.values()), step, s -> Component.translatable(s.key),
                0xFF6B5325, GOLD, Component.translatable("xcframe.edit.step"), v -> step = v));

        // Row 3 (Right): WaterFrames 3×3 directional move + center-reset pad.
        addRenderableWidget(new XCWidgets.MovePad(x + 208, panelY + ROTATE_ROW_Y, 68,
                Component.translatable("xcframe.edit.move_pad"), this::nudge, this::resetOffset, this::padTooltip));

        // Row 4 (Bottom bar): Library, Upload, Delete, Save.
        int bottom = panelY + BOTTOM_ROW_Y;
        addRenderableWidget(new XCWidgets.FlatButton(font, x, bottom, 68, 22,
                Component.translatable("xcframe.edit.library"), XCWidgets.Tone.AQUA, PixelIcons::gallery,
                () -> minecraft.gui.setScreen(new LibraryScreen(this, name -> {
                    media = name;
                    adoptAspect();
                    scheduleAutoSave(60);
                }))));

        XCWidgets.FlatButton uploadButton = addRenderableWidget(new XCWidgets.FlatButton(font, x + 72, bottom, 66, 22,
                Component.translatable("xcframe.edit.upload"), XCWidgets.Tone.GOLD, PixelIcons::upload,
                () -> minecraft.gui.setScreen(new UploadScreen(this, name -> {
                    media = name;
                    LibraryScreen.requestKnown();
                    scheduleAutoSave(60);
                }))));
        uploadButton.active = XCFrameClient.get().uploads().allowed();

        deleteButton = addRenderableWidget(new XCWidgets.FlatButton(font, x + 144, bottom, 64, 22,
                Component.translatable(confirmDelete ? "xcframe.edit.delete_short_confirm" : "xcframe.edit.delete"),
                confirmDelete ? XCWidgets.Tone.DANGER : XCWidgets.Tone.RED,
                confirmDelete ? PixelIcons::warning : PixelIcons::trash, this::delete));
        deleteButton.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.delete_tip")));

        saveButton = addRenderableWidget(new XCWidgets.FlatButton(font, x + 212, bottom, 64, 22,
                Component.translatable("xcframe.edit.save"), XCWidgets.Tone.GREEN, PixelIcons::floppy,
                this::saveAndClose));
        saveButton.setTooltip(Tooltip.create(Component.translatable("xcframe.edit.save_tip")));

        refreshStatusBadge();
    }

    private Component padTooltip(int[] dir) {
        if (dir[0] == 0 && dir[1] == 0) {
            return Component.translatable("xcframe.edit.reset_offset");
        }
        String stepText = Component.translatable(step.key).getString();
        return Component.translatable("xcframe.edit.nudge_tip",
                (dir[0] > 0 ? "+" : dir[0] < 0 ? "-" : "0"),
                (dir[1] > 0 ? "+" : dir[1] < 0 ? "-" : "0"),
                stepText);
    }

    private void onMediaTyped(String value) {
        media = value.trim();
        confirmDelete = false;
        resetDeleteButton();
        refreshStatusBadge();
        if (isUnchangedMedia()) {
            return;
        }
        if (isAutoSaveableMedia(media)) {
            scheduleAutoSave(looksLikeUrl(media) ? URL_AUTOSAVE_MS : TEXT_AUTOSAVE_MS);
        } else if (!media.isEmpty()) {
            dirty = true;
            autoSaveAt = 0;
            setStatus(Component.translatable("xcframe.edit.press_save"), GOLD);
        }
    }

    private boolean isAutoSaveableMedia(String value) {
        if (value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (Hashes.isValid(lower) || LibraryScreen.known(lower) != null) {
            return true;
        }
        return looksLikeUrl(value);
    }

    private static boolean looksLikeUrl(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (!(lower.startsWith("https://") || lower.startsWith("http://"))) {
            return false;
        }
        int hostStart = lower.indexOf("://") + 3;
        return value.indexOf('.', hostStart) > hostStart + 1 && value.length() > hostStart + 4;
    }

    private void setBoxes() {
        updatingBoxes = true;
        widthBox.setValue(format(width));
        heightBox.setValue(format(height));
        updatingBoxes = false;
    }

    private static String format(float value) {
        String s = String.format(Locale.ROOT, "%.4f", value);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private float aspect() {
        int[] size = previewMediaSize();
        if (size[0] > 0 && size[1] > 0) {
            return (float) size[0] / size[1];
        }
        return width / height;
    }

    private void stepSize(boolean changeWidth, int direction) {
        float delta = direction * step.blocks;
        float ratio = width / height;
        float newW = width;
        float newH = height;
        if (changeWidth) {
            newW = Math.clamp(width + delta, 0.0625f, 256f);
            if (lockAspect) {
                newH = Math.clamp(newW / ratio, 0.0625f, 256f);
            }
        } else {
            newH = Math.clamp(height + delta, 0.0625f, 256f);
            if (lockAspect) {
                newW = Math.clamp(newH * ratio, 0.0625f, 256f);
            }
        }
        width = newW;
        height = newH;
        sizeValid = true;
        setBoxes();
        scheduleAutoSave(CONTROL_AUTOSAVE_MS);
    }

    private void matchAspect(boolean adjustWidth) {
        float targetAspect = aspect();
        if (adjustWidth) {
            width = Math.clamp(height * targetAspect, 0.0625f, 256f);
        } else {
            height = Math.clamp(width / targetAspect, 0.0625f, 256f);
        }
        sizeValid = true;
        setBoxes();
        scheduleAutoSave(CONTROL_AUTOSAVE_MS);
    }

    private void sizeTyped(boolean widthChanged) {
        if (updatingBoxes) {
            return;
        }
        try {
            float w = Float.parseFloat(widthBox.getValue().replace(',', '.'));
            float h = Float.parseFloat(heightBox.getValue().replace(',', '.'));
            if (!(w > 0 && h > 0 && w <= 256 && h <= 256)) {
                throw new NumberFormatException();
            }
            if (lockAspect) {
                float ratio = width / height;
                if (widthChanged) {
                    h = w / ratio;
                } else {
                    w = h * ratio;
                }
            }
            if (!(w >= 0.0625f && h >= 0.0625f && w <= 256 && h <= 256)) {
                throw new NumberFormatException();
            }
            width = w;
            height = h;
            sizeValid = true;
            if (lockAspect) {
                updatingBoxes = true;
                if (widthChanged) {
                    heightBox.setValue(format(height));
                } else {
                    widthBox.setValue(format(width));
                }
                updatingBoxes = false;
            }
            scheduleAutoSave(TEXT_AUTOSAVE_MS);
        } catch (NumberFormatException e) {
            sizeValid = false;
            autoSaveAt = 0;
            setStatus(Component.translatable("xcframe.edit.bad_size"), RED);
        }
    }

    private void adoptAspect() {
        if (lockAspect) {
            height = Math.clamp(width / aspect(), 0.0625f, 256f);
            if (widthBox != null) {
                setBoxes();
            }
        }
    }

    private void nudge(int du, int dv) {
        offsetU = Math.clamp(offsetU + du * step.blocks, -64f, 64f);
        offsetV = Math.clamp(offsetV + dv * step.blocks, -64f, 64f);
        scheduleAutoSave(CONTROL_AUTOSAVE_MS);
    }

    private void resetOffset() {
        if (offsetU == 0f && offsetV == 0f) {
            return;
        }
        offsetU = 0f;
        offsetV = 0f;
        scheduleAutoSave(CONTROL_AUTOSAVE_MS);
    }

    private void setStatus(Component text, int color) {
        status = text;
        statusColor = color;
    }

    private boolean isUnchangedMedia() {
        return media.isEmpty()
                || (!savedMedia.isEmpty() && media.equalsIgnoreCase(savedMedia))
                || (!original.mediaName().isEmpty() && media.equalsIgnoreCase(original.mediaName())
                    && savedMedia.equalsIgnoreCase(original.mediaName()))
                || media.equalsIgnoreCase(original.mediaHash());
    }

    private void scheduleAutoSave(long delayMs) {
        if (deleting) {
            return;
        }
        confirmDelete = false;
        resetDeleteButton();
        dirty = true;
        if (!sizeValid) {
            autoSaveAt = 0;
            return;
        }
        autoSaveAt = System.currentTimeMillis() + delayMs;
        setStatus(Component.translatable("xcframe.edit.autosaving"), LIGHT_AQUA);
    }

    private void sendSave(boolean closeOnDone) {
        if (deleting) {
            return;
        }
        if (!sizeValid) {
            setStatus(Component.translatable("xcframe.edit.bad_size"), RED);
            return;
        }
        if (closeOnDone) {
            closeAfterSave = true;
        }
        if (saving) {
            resyncAfterSave = true;
            return;
        }
        autoSaveAt = 0;
        dirty = false;
        saving = true;
        String requestedMedia = isUnchangedMedia() ? "" : media;
        lastSentMedia = requestedMedia.isEmpty() ? savedMedia : requestedMedia;
        XCFrameClient.get().network().send(new FrameEditPacket(original.id(), false, requestedMedia, width, height,
                offsetU, offsetV, rotation, fit, fullBright, filter));
        setStatus(Component.translatable("xcframe.edit.saving"), LIGHT_AQUA);
    }

    private void saveAndClose() {
        if (deleting) {
            return;
        }
        if (dirty || autoSaveAt > 0 || saving || !isUnchangedMedia()) {
            sendSave(true);
        } else {
            minecraft.gui.setScreen(null);
        }
    }

    private void resetDeleteButton() {
        if (deleteButton != null) {
            deleteButton.style(XCWidgets.Tone.RED, PixelIcons::trash, Component.translatable("xcframe.edit.delete"));
        }
    }

    private void delete() {
        if (deleting) {
            return;
        }
        if (!confirmDelete) {
            confirmDelete = true;
            deleteButton.style(XCWidgets.Tone.DANGER, PixelIcons::warning,
                    Component.translatable("xcframe.edit.delete_short_confirm"));
            setStatus(Component.translatable("xcframe.edit.delete_confirm"), BRIGHT_RED);
            return;
        }
        deleting = true;
        autoSaveAt = 0;
        dirty = false;
        resyncAfterSave = false;
        closeAfterSave = true;
        saveButton.active = false;
        deleteButton.active = false;
        XCFrameClient.get().network().send(FrameEditPacket.delete(original.id()));
        setStatus(Component.translatable("xcframe.edit.saving"), LIGHT_AQUA);
    }

    public void onResult(EditResultPacket result) {
        if (!result.id().equals(original.id())) {
            return;
        }
        saving = false;
        if (deleting) {
            if (result.ok()) {
                minecraft.gui.setScreen(null);
            } else {
                deleting = false;
                saveButton.active = true;
                deleteButton.active = true;
                confirmDelete = false;
                resetDeleteButton();
                setStatus(Component.literal(result.message()), RED);
            }
            return;
        }
        if (result.ok()) {
            if (!lastSentMedia.isEmpty()) {
                savedMedia = lastSentMedia;
            }
            if (resyncAfterSave) {
                resyncAfterSave = false;
                sendSave(closeAfterSave);
                return;
            }
            if (closeAfterSave) {
                minecraft.gui.setScreen(null);
                return;
            }
            setStatus(Component.translatable("xcframe.edit.saved"), GREEN);
            refreshStatusBadge();
        } else {
            closeAfterSave = false;
            resyncAfterSave = false;
            setStatus(Component.literal(result.message()), RED);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (autoSaveAt > 0 && System.currentTimeMillis() >= autoSaveAt && !saving && !deleting && sizeValid) {
            sendSave(false);
        }
        refreshStatusBadge();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            if (mediaBox.isFocused() || widthBox.isFocused() || heightBox.isFocused()) {
                sendSave(false);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        // Flush any pending auto-save so closing with ESC or X never drops the last edit.
        if (!deleting && sizeValid && (dirty || autoSaveAt > 0) && (isUnchangedMedia() || isAutoSaveableMedia(media))) {
            sendSave(false);
        }
        super.onClose();
    }

    private void refreshStatusBadge() {
        if (statusBadge == null) {
            return;
        }
        if (media.isEmpty()) {
            statusBadge.update(XCWidgets.StatusBadge.Kind.INVALID, null,
                    Component.translatable("xcframe.edit.status_empty"));
            return;
        }
        String hash = previewHash();
        if (isUnchangedMedia() || LibraryScreen.known(media.toLowerCase(Locale.ROOT)) != null
                || Hashes.isValid(media.toLowerCase(Locale.ROOT))) {
            Identifier thumb = null;
            if (hash != null) {
                MediaManager.Media loaded = XCFrameClient.get().media().get(hash);
                if (loaded.drawable()) {
                    thumb = loaded.frame(0);
                }
            }
            int[] sz = previewMediaSize();
            Component tip = sz[0] > 0 && sz[1] > 0
                    ? Component.translatable("xcframe.edit.status_ready_size", sz[0] + "×" + sz[1])
                    : Component.translatable("xcframe.edit.status_ready");
            statusBadge.update(XCWidgets.StatusBadge.Kind.READY, thumb, tip);
        } else if (looksLikeUrl(media)) {
            statusBadge.update(XCWidgets.StatusBadge.Kind.PENDING, null,
                    Component.translatable("xcframe.edit.status_url"));
        } else {
            statusBadge.update(XCWidgets.StatusBadge.Kind.INVALID, null,
                    Component.translatable("xcframe.edit.status_unknown"));
        }
    }

    // ---- live preview ---------------------------------------------------------------------------------------

    private @Nullable String previewHash() {
        if (isUnchangedMedia()) {
            FrameStore.Entry current = XCFrameClient.get().frames().get(original.id());
            return current != null ? current.data().mediaHash() : original.mediaHash();
        }
        String lower = media.toLowerCase(Locale.ROOT);
        if (Hashes.isValid(lower)) {
            return lower;
        }
        LibraryListPacket.Entry entry = LibraryScreen.known(lower);
        return entry == null ? original.mediaHash() : entry.hash();
    }

    private int[] previewMediaSize() {
        if (!isUnchangedMedia()) {
            LibraryListPacket.Entry entry = LibraryScreen.known(media.toLowerCase(Locale.ROOT));
            if (entry != null) {
                return new int[]{entry.width(), entry.height()};
            }
        }
        FrameStore.Entry current = XCFrameClient.get().frames().get(original.id());
        FrameData base = current != null ? current.data() : original;
        return new int[]{base.mediaWidth(), base.mediaHeight()};
    }

    @Override
    public FrameStore.@Nullable Entry previewFor(FrameData frame) {
        if (!frame.id().equals(original.id())) {
            return null;
        }
        int[] size = previewMediaSize();
        String hash = previewHash();
        LibraryListPacket.Entry known = isUnchangedMedia() ? null : LibraryScreen.known(media.toLowerCase(Locale.ROOT));
        FrameData data = new FrameData(original.id(), original.world(), original.x(), original.y(), original.z(),
                original.facing(), rotation, width, height, offsetU, offsetV, hash == null ? frame.mediaHash() : hash,
                known != null ? known.name() : frame.mediaName(),
                known != null ? known.type() : frame.mediaType(), size[0], size[1], frame.animStart(), fit,
                fullBright, filter, original.editable());
        return FrameStore.entry(data);
    }

    @Override
    public FrameStore.@Nullable Entry extra() {
        return null;
    }

    @Override
    public void removed() {
        XCFrameClient.get().renderer().preview(null);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int x = left();

        label(graphics, Component.translatable("xcframe.edit.media"), x, panelY + IMAGE_LABEL_Y, LAVENDER);
        label(graphics, Component.translatable("xcframe.edit.size"), x, panelY + SIZE_LABEL_Y, LAVENDER);

        divider(graphics, panelY + DIVIDER1_Y);
        PixelIcons.rotate(graphics, x + 2, panelY + ROTATE_ROW_Y + 2, LIGHT_AQUA);
        PixelIcons.fitMode(graphics, x + 2, panelY + FIT_ROW_Y + 2, LAVENDER);
        PixelIcons.pixels(graphics, x + 2, panelY + FILTER_ROW_Y + 2, GREEN);
        PixelIcons.stepGrid(graphics, x + 2, panelY + STEP_ROW_Y + 2, GOLD);

        // Auto-save status on the left (clipped to left column), live offset centered below the 3×3 pad.
        graphics.enableScissor(x, panelY + STATUS_ROW_Y - 1, x + 202, panelY + STATUS_ROW_Y + 11);
        if (!status.getString().isEmpty()) {
            graphics.text(font, status, x, panelY + STATUS_ROW_Y, statusColor, true);
        } else {
            int[] sz = previewMediaSize();
            Component info = sz[0] > 0 && sz[1] > 0
                    ? Component.literal(sz[0] + "×" + sz[1] + " px · ").append(Component.translatable("xcframe.edit.autosave_ready"))
                    : Component.translatable("xcframe.edit.autosave_ready");
            graphics.text(font, info, x, panelY + STATUS_ROW_Y, MUTED, true);
        }
        graphics.disableScissor();
        String offsetText = format(offsetU) + ", " + format(offsetV);
        graphics.centeredText(font, offsetText, x + 208 + 34, panelY + STATUS_ROW_Y, LIGHT_AQUA);

        divider(graphics, panelY + DIVIDER2_Y);
    }
}
