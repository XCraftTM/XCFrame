package dev.xcrafttm.xcframe.fabric.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Shared look for XCFrame screens: one calm dark panel on the left with an aqua frame, so the world (and the live
 * preview of the frame being edited) stays visible on the right. Texts are left-aligned and colourful.
 */
abstract class XCScreen extends Screen {

    static final int AQUA = 0xFF2EE6D6;
    static final int LIGHT_AQUA = 0xFF7AF0FF;
    static final int LAVENDER = 0xFFB8A8FF;
    static final int GOLD = 0xFFFFD27A;
    static final int GREEN = 0xFF7DFFB0;
    static final int RED = 0xFFFF7A7A;
    static final int WHITE = 0xFFFFFFFF;
    private static final int PANEL = 0xD80E1A22;

    static final int PAD = 10;
    static final int ROW = 24;

    protected final @Nullable Screen parent;
    protected int panelX = 8;
    protected int panelY = 8;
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

    /** Top of content row {@code n} (row 0 is just below the title). */
    protected int row(int n) {
        return panelY + 26 + n * ROW;
    }

    @Override
    protected void init() {
        panelY = Math.max(4, Math.min(8, (height - panelHeight) / 2));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (minecraft == null || minecraft.level == null) {
            super.extractBackground(graphics, mouseX, mouseY, a);
        }
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, PANEL);
        graphics.outline(panelX, panelY, panelWidth, panelHeight, AQUA);
        graphics.text(font, title, left(), panelY + 9, LIGHT_AQUA, true);
    }

    protected void label(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
        graphics.text(font, text, x, y, color, true);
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
