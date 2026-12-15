package dev.xcrafttm.xcframe.fabric.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Shared WaterFrames-inspired dark slate-navy panel centered on screen with a crisp dark frame, header bar,
 * top-right close button and left-aligned colourful labels.
 */
abstract class XCScreen extends Screen {

    static final int AQUA = 0xFF47DCE8;
    static final int LIGHT_AQUA = 0xFF7AF0FF;
    static final int LAVENDER = 0xFFC2D4E8;
    static final int GOLD = 0xFFFFD27A;
    static final int GREEN = 0xFF7DFFB0;
    static final int RED = 0xFFFF7A7A;
    static final int BRIGHT_RED = 0xFFFF5555;
    static final int MUTED = 0xFF9EB0C4;
    static final int WHITE = 0xFFFFFFFF;

    private static final int OUTER_BORDER = 0xFF0A111B;
    private static final int OUTER_FRAME = 0xFF152233;
    private static final int PANEL_BODY = 0xF4213349;
    private static final int INNER_HIGHLIGHT = 0xFF2D4562;
    private static final int HEADER_BG = 0xFF162436;
    private static final int DIVIDER_DARK = 0xFF121D2B;
    private static final int DIVIDER_LIGHT = 0x2E7FA6CE;

    static final int HEADER_H = 22;
    static final int PAD = 10;
    static final int ROW = 24;

    protected final @Nullable Screen parent;
    protected int panelX;
    protected int panelY;
    protected int panelWidth;
    protected int panelHeight;

    protected XCScreen(Component title, @Nullable Screen parent, int panelWidth, int panelHeight) {
        super(title);
        this.parent = parent;
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
    }

    /** Left edge for content. */
    protected int left() {
        return panelX + PAD;
    }

    /** Usable content width inside horizontal padding. */
    protected int contentWidth() {
        return panelWidth - 2 * PAD;
    }

    /** Top of content row {@code n} (row 0 is just below the header bar). */
    protected int row(int n) {
        return panelY + HEADER_H + 8 + n * ROW;
    }

    @Override
    protected void init() {
        panelX = Math.max(4, (width - panelWidth) / 2);
        panelY = Math.max(4, (height - panelHeight) / 2);
        // Compact close button in the top-right corner of the header bar.
        addRenderableWidget(new XCWidgets.IconBoxButton(panelX + panelWidth - 20, panelY + 4, 15, 14,
                Component.translatable("xcframe.close"), PixelIcons::cross, 10, XCWidgets.Tone.SLATE, this::onClose));
    }

    //? if >=26.4 {
    /*@Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft == null || minecraft.level == null) {
            super.extractBackground(graphics);
        }
        drawPanelChrome(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        renderContent(graphics);
    }
    *///?} else {
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (minecraft == null || minecraft.level == null) {
            super.extractBackground(graphics, mouseX, mouseY, a);
        }
        drawPanelChrome(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        renderContent(graphics);
    }
    //?}

    protected void renderContent(GuiGraphicsExtractor graphics) {
    }

    private void drawPanelChrome(GuiGraphicsExtractor graphics) {
        // Subtle drop shadow + WaterFrames dark slate-navy window frame.
        graphics.fill(panelX + 3, panelY + 3, panelX + panelWidth + 3, panelY + panelHeight + 3, 0x55000000);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, OUTER_FRAME);
        graphics.outline(panelX, panelY, panelWidth, panelHeight, OUTER_BORDER);
        // Header strip.
        graphics.fill(panelX + 2, panelY + 2, panelX + panelWidth - 2, panelY + HEADER_H, HEADER_BG);
        graphics.text(font, title, left(), panelY + 7, LIGHT_AQUA, true);
        // Main body panel with subtle bevel.
        graphics.fill(panelX + 2, panelY + HEADER_H, panelX + panelWidth - 2, panelY + panelHeight - 2, PANEL_BODY);
        graphics.fill(panelX + 2, panelY + HEADER_H, panelX + panelWidth - 2, panelY + HEADER_H + 1, DIVIDER_DARK);
        graphics.fill(panelX + 2, panelY + HEADER_H + 1, panelX + panelWidth - 2, panelY + HEADER_H + 2, INNER_HIGHLIGHT);
    }

    protected void divider(GuiGraphicsExtractor graphics, int y) {
        graphics.fill(left(), y, panelX + panelWidth - PAD, y + 1, DIVIDER_DARK);
        graphics.fill(left(), y + 1, panelX + panelWidth - PAD, y + 2, DIVIDER_LIGHT);
    }

    protected void label(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        graphics.text(font, text, x, y, color, true);
    }

    /** Styles a component with an RGB color (strips alpha from ARGB constants). */
    static MutableComponent colored(MutableComponent text, int argb) {
        return text.withColor(argb & 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
        }
    }
}
