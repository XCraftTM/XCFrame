package dev.xcrafttm.xcframe.fabric.ui;

import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.packet.EditResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameEditPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.Hashes;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryListPacket;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import dev.xcrafttm.xcframe.fabric.render.FrameRenderer;
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Right-click editor for one frame: change image, size (with aspect lock), position along the wall, rotation, fit
 * mode and lighting, or delete it. The world shows a live preview; nothing is sent before "Apply".
 */
public final class EditScreen extends XCScreen implements FrameRenderer.Preview {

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

    private final FrameData original;
    private String media = "";
    private float width;
    private float height;
    private float offsetU;
    private float offsetV;
    private int rotation;
    private FitMode fit;
    private boolean fullBright;
    private boolean lockAspect = true;
    private Step step = Step.BLOCK;
    private boolean confirmDelete;
    private boolean waiting;
    private Component status = Component.empty();
    private int statusColor = LAVENDER;

    private EditBox mediaBox;
    private EditBox widthBox;
    private EditBox heightBox;
    private Button deleteButton;
    private Button applyButton;
    private boolean updatingBoxes;

    public EditScreen(FrameData frame) {
        super(Component.translatable("xcframe.edit.title"), null, 226, 258);
        this.original = frame;
        this.width = frame.width();
        this.height = frame.height();
        this.offsetU = frame.offsetU();
        this.offsetV = frame.offsetV();
        this.rotation = frame.rotation();
        this.fit = frame.fitMode();
        this.fullBright = frame.fullBright();
    }

    @Override
    protected void init() {
        super.init();
        XCFrameClient.get().renderer().preview(this);
        LibraryScreen.requestKnown();
        int x = left();
        int half = (panelWidth - 2 * PAD - 4) / 2;

        mediaBox = addRenderableWidget(new EditBox(font, x, row(0) + 10, panelWidth - 2 * PAD, 18,
                Component.translatable("xcframe.edit.media")));
        mediaBox.setMaxLength(2048);
        mediaBox.setHint(Component.translatable("xcframe.edit.media_hint"));
        mediaBox.setValue(media);
        mediaBox.setResponder(value -> media = value.trim());

        addRenderableWidget(Button.builder(Component.translatable("xcframe.edit.library"),
                b -> minecraft.gui.setScreen(new LibraryScreen(this, name -> {
                    media = name;
                    adoptAspect();
                }))).bounds(x, row(1) + 8, half, 20).build());
        Button uploadButton = addRenderableWidget(Button.builder(Component.translatable("xcframe.edit.upload"),
                b -> minecraft.gui.setScreen(new UploadScreen(this, name -> {
                    media = name;
                    LibraryScreen.requestKnown();
                }))).bounds(x + half + 4, row(1) + 8, half, 20).build());
        uploadButton.active = XCFrameClient.get().uploads().allowed();

        int sizeY = row(2) + 18;
        widthBox = addRenderableWidget(new EditBox(font, x, sizeY, 50, 18, Component.translatable("xcframe.edit.width")));
        heightBox = addRenderableWidget(new EditBox(font, x + 64, sizeY, 50, 18,
                Component.translatable("xcframe.edit.height")));
        setBoxes();
        widthBox.setResponder(value -> sizeTyped(true));
        heightBox.setResponder(value -> sizeTyped(false));
        addRenderableWidget(CycleButton.onOffBuilder(lockAspect)
                .create(x + 120, sizeY - 1, panelWidth - 2 * PAD - 120, 20, Component.translatable("xcframe.edit.lock"),
                        (button, value) -> lockAspect = value));

        int moveY = row(3) + 20;
        addRenderableWidget(Button.builder(Component.literal("↑"), b -> nudge(0, 1)).bounds(x, moveY, 22, 20).build());
        addRenderableWidget(Button.builder(Component.literal("↓"), b -> nudge(0, -1)).bounds(x + 24, moveY, 22, 20).build());
        addRenderableWidget(Button.builder(Component.literal("←"), b -> nudge(-1, 0)).bounds(x + 48, moveY, 22, 20).build());
        addRenderableWidget(Button.builder(Component.literal("→"), b -> nudge(1, 0)).bounds(x + 72, moveY, 22, 20).build());
        addRenderableWidget(CycleButton.<Step>builder(s -> Component.translatable(s.key), step)
                .withValues(List.of(Step.values()))
                .create(x + 98, moveY, panelWidth - 2 * PAD - 98, 20, Component.translatable("xcframe.edit.step"),
                        (button, value) -> step = value));

        int optY = row(5) + 4;
        addRenderableWidget(CycleButton.<Integer>builder(r -> Component.literal(r * 90 + "°"), rotation)
                .withValues(List.of(0, 1, 2, 3))
                .create(x, optY, half, 20, Component.translatable("xcframe.edit.rotation"),
                        (button, value) -> rotation = value));
        addRenderableWidget(CycleButton.<FitMode>builder(
                        m -> Component.translatable("xcframe.fit." + m.name().toLowerCase(Locale.ROOT)), fit)
                .withValues(List.of(FitMode.values()))
                .create(x + half + 4, optY, half, 20, Component.translatable("xcframe.edit.fit"),
                        (button, value) -> fit = value));
        addRenderableWidget(CycleButton.<Boolean>builder(b -> Component.translatable(b
                                ? "xcframe.edit.light.bright" : "xcframe.edit.light.world"), fullBright)
                .withValues(List.of(false, true))
                .create(x, optY + 24, half, 20, Component.translatable("xcframe.edit.light"),
                        (button, value) -> fullBright = value));
        deleteButton = addRenderableWidget(Button.builder(Component.translatable("xcframe.edit.delete"),
                b -> delete()).bounds(x + half + 4, optY + 24, half, 20).build());

        int bottom = panelY + panelHeight - 30;
        applyButton = addRenderableWidget(Button.builder(Component.translatable("xcframe.edit.apply"), b -> apply())
                .bounds(x, bottom, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("xcframe.cancel"), b -> onClose())
                .bounds(x + half + 4, bottom, half, 20).build());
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
                float aspect = width / height;
                if (widthChanged) {
                    h = w / aspect;
                } else {
                    w = h * aspect;
                }
            }
            width = w;
            height = h;
            if (lockAspect) {
                updatingBoxes = true;
                if (widthChanged) {
                    heightBox.setValue(format(height));
                } else {
                    widthBox.setValue(format(width));
                }
                updatingBoxes = false;
            }
            setStatus(Component.empty(), LAVENDER);
        } catch (NumberFormatException e) {
            setStatus(Component.translatable("xcframe.edit.bad_size"), RED);
        }
    }

    /** After picking a new image with the aspect lock on, keep the width and follow the new aspect ratio. */
    private void adoptAspect() {
        if (lockAspect) {
            height = Math.max(0.0625f, width / aspect());
            if (widthBox != null) {
                setBoxes();
            }
        }
    }

    private void nudge(int du, int dv) {
        offsetU += du * step.blocks;
        offsetV += dv * step.blocks;
    }

    private void setStatus(Component text, int color) {
        status = text;
        statusColor = color;
    }

    private void delete() {
        if (!confirmDelete) {
            confirmDelete = true;
            deleteButton.setMessage(Component.translatable("xcframe.edit.delete_confirm"));
            return;
        }
        waiting = true;
        XCFrameClient.get().network().send(FrameEditPacket.delete(original.id()));
        setStatus(Component.translatable("xcframe.edit.saving"), LIGHT_AQUA);
    }

    private void apply() {
        if (waiting) {
            return;
        }
        waiting = true;
        applyButton.active = false;
        XCFrameClient.get().network().send(new FrameEditPacket(original.id(), false, media, width, height, offsetU,
                offsetV, rotation, fit, fullBright));
        setStatus(Component.translatable("xcframe.edit.saving"), LIGHT_AQUA);
    }

    public void onResult(EditResultPacket result) {
        if (!result.id().equals(original.id())) {
            return;
        }
        waiting = false;
        applyButton.active = true;
        if (result.ok()) {
            minecraft.gui.setScreen(null);
        } else {
            setStatus(Component.literal(result.message()), RED);
        }
    }

    // ---- live preview ---------------------------------------------------------------------------------------

    private @Nullable String previewHash() {
        if (media.isEmpty()) {
            return original.mediaHash();
        }
        String lower = media.toLowerCase(Locale.ROOT);
        if (Hashes.isValid(lower)) {
            return lower;
        }
        LibraryListPacket.Entry entry = LibraryScreen.known(lower);
        return entry == null ? original.mediaHash() : entry.hash();
    }

    private int[] previewMediaSize() {
        if (!media.isEmpty()) {
            LibraryListPacket.Entry entry = LibraryScreen.known(media.toLowerCase(Locale.ROOT));
            if (entry != null) {
                return new int[]{entry.width(), entry.height()};
            }
        }
        return new int[]{original.mediaWidth(), original.mediaHeight()};
    }

    @Override
    public FrameStore.@Nullable Entry previewFor(FrameData frame) {
        if (!frame.id().equals(original.id())) {
            return null;
        }
        int[] size = previewMediaSize();
        String hash = previewHash();
        FrameData data = new FrameData(original.id(), original.world(), original.x(), original.y(), original.z(),
                original.facing(), rotation, width, height, offsetU, offsetV, hash == null ? original.mediaHash() : hash,
                original.mediaType(), size[0], size[1], original.animStart(), fit, fullBright, original.editable());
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
        label(graphics, Component.translatable("xcframe.edit.media"), x, row(0), LAVENDER);
        label(graphics, Component.translatable("xcframe.edit.size"), x, row(2) + 8, LAVENDER);
        label(graphics, Component.literal("×").withColor(WHITE & 0xFFFFFF), x + 54, row(2) + 23, WHITE);
        label(graphics, Component.translatable("xcframe.edit.move", format(offsetU), format(offsetV)), x,
                row(3) + 10, LAVENDER);
        label(graphics, Component.translatable("xcframe.edit.options"), x, row(4) + 18, LAVENDER);
        graphics.textWithWordWrap(font, status, x, panelY + panelHeight - 52, panelWidth - 2 * PAD, statusColor, true);
    }
}
