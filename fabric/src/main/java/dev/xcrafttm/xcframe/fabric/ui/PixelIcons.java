package dev.xcrafttm.xcframe.fabric.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Crisp 1-pixel procedural icons for the WaterFrames-inspired dark slate UI. Drawn directly via {@code fill} so
 * every icon stays sharp at any Minecraft GUI scale without extra sprite sheets.
 */
final class PixelIcons {

    @FunctionalInterface
    interface Icon {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int color);
    }

    private PixelIcons() {
    }

    /** 10×10 checkmark. */
    static void check(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y + 5, x + 3, y + 7, c);
        g.fill(x + 2, y + 6, x + 4, y + 8, c);
        g.fill(x + 3, y + 7, x + 5, y + 9, c);
        g.fill(x + 4, y + 6, x + 6, y + 8, c);
        g.fill(x + 5, y + 5, x + 7, y + 7, c);
        g.fill(x + 6, y + 4, x + 8, y + 6, c);
        g.fill(x + 7, y + 3, x + 9, y + 5, c);
        g.fill(x + 8, y + 2, x + 10, y + 4, c);
    }

    /** 10×10 bold X (WaterFrames status/close style). */
    static void cross(GuiGraphicsExtractor g, int x, int y, int c) {
        for (int i = 0; i < 8; i++) {
            g.fill(x + 1 + i, y + 1 + i, x + 3 + i, y + 3 + i, c);
            g.fill(x + 8 - i, y + 1 + i, x + 10 - i, y + 3 + i, c);
        }
    }

    /** 10×10 question mark for URLs / uncached names. */
    static void question(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 3, y + 1, x + 7, y + 2, c);
        g.fill(x + 2, y + 2, x + 4, y + 4, c);
        g.fill(x + 6, y + 2, x + 8, y + 5, c);
        g.fill(x + 4, y + 4, x + 7, y + 6, c);
        g.fill(x + 4, y + 6, x + 6, y + 7, c);
        g.fill(x + 4, y + 8, x + 6, y + 10, c);
    }

    /** 14×14 frame with horizontal double-arrow (↔), matching WaterFrames' width button. */
    static void widthFrame(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y + 1, x + 13, y + 13, 0xFF8CA6C8);
        g.outline(x + 1, y + 1, 12, 12, 0xFF334966);
        g.fill(x + 2, y + 2, x + 12, y + 12, 0xFFA4BEDE);
        // Horizontal arrow in crisp white/accent.
        g.fill(x + 3, y + 6, x + 11, y + 8, c);
        g.fill(x + 4, y + 5, x + 5, y + 9, c);
        g.fill(x + 5, y + 4, x + 6, y + 10, c);
        g.fill(x + 9, y + 5, x + 10, y + 9, c);
        g.fill(x + 8, y + 4, x + 9, y + 10, c);
    }

    /** 14×14 frame with vertical double-arrow (↕), matching WaterFrames' height button. */
    static void heightFrame(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y + 1, x + 13, y + 13, 0xFF8CA6C8);
        g.outline(x + 1, y + 1, 12, 12, 0xFF334966);
        g.fill(x + 2, y + 2, x + 12, y + 12, 0xFFA4BEDE);
        // Vertical arrow.
        g.fill(x + 6, y + 3, x + 8, y + 11, c);
        g.fill(x + 5, y + 4, x + 9, y + 5, c);
        g.fill(x + 4, y + 5, x + 10, y + 6, c);
        g.fill(x + 5, y + 9, x + 9, y + 10, c);
        g.fill(x + 4, y + 8, x + 10, y + 9, c);
    }

    /** 14×14 rotation icon (two curved/stepped arrows). */
    static void rotate(GuiGraphicsExtractor g, int x, int y, int c) {
        // Top arc + right arrowhead.
        g.fill(x + 4, y + 2, x + 10, y + 4, c);
        g.fill(x + 3, y + 3, x + 5, y + 6, c);
        g.fill(x + 9, y + 3, x + 11, y + 5, c);
        g.fill(x + 8, y + 5, x + 12, y + 6, c);
        g.fill(x + 10, y + 2, x + 12, y + 6, c);
        // Bottom arc + left arrowhead.
        g.fill(x + 4, y + 10, x + 10, y + 12, c);
        g.fill(x + 9, y + 8, x + 11, y + 11, c);
        g.fill(x + 3, y + 9, x + 5, y + 11, c);
        g.fill(x + 2, y + 8, x + 6, y + 9, c);
        g.fill(x + 2, y + 8, x + 4, y + 12, c);
    }

    /** 14×14 layered image / fit-mode icon. */
    static void fitMode(GuiGraphicsExtractor g, int x, int y, int c) {
        int dim = (c & 0x00FFFFFF) | 0x88000000;
        g.outline(x + 1, y + 1, 9, 9, dim);
        g.fill(x + 4, y + 4, x + 13, y + 13, 0xFF283B52);
        g.outline(x + 4, y + 4, 9, 9, c);
        // Mini mountain inside front frame.
        g.fill(x + 6, y + 10, x + 11, y + 11, c);
        g.fill(x + 7, y + 9, x + 10, y + 10, c);
        g.fill(x + 8, y + 8, x + 9, y + 9, c);
    }

    /** 14×14 step / grid-snap icon. */
    static void stepGrid(GuiGraphicsExtractor g, int x, int y, int c) {
        int dim = (c & 0x00FFFFFF) | 0x99000000;
        g.outline(x + 1, y + 1, 12, 12, dim);
        g.fill(x + 5, y + 2, x + 6, y + 12, dim);
        g.fill(x + 9, y + 2, x + 10, y + 12, dim);
        g.fill(x + 2, y + 5, x + 12, y + 6, dim);
        g.fill(x + 2, y + 9, x + 12, y + 10, dim);
        g.fill(x + 6, y + 6, x + 9, y + 9, c);
    }

    /** 14×14 checkerboard: the per-frame pixel (sharp/smooth) setting. */
    static void pixels(GuiGraphicsExtractor g, int x, int y, int c) {
        int dim = (c & 0x00FFFFFF) | 0x66000000;
        g.outline(x + 1, y + 1, 12, 12, dim);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 2 + col * 3 + (col > 0 ? 1 : 0);
                int py = y + 2 + row * 3 + (row > 0 ? 1 : 0);
                g.fill(px, py, px + 3, py + 3, ((row + col) & 1) == 0 ? c : dim);
            }
        }
    }

    /** 10×10 mountain+sun picture icon for Library button. */
    static void gallery(GuiGraphicsExtractor g, int x, int y, int c) {
        g.outline(x, y + 1, 10, 8, c);
        // Sun dot.
        g.fill(x + 7, y + 3, x + 8, y + 4, 0xFFFFE082);
        // Mountain peaks.
        g.fill(x + 2, y + 7, x + 8, y + 8, c);
        g.fill(x + 3, y + 6, x + 6, y + 7, c);
        g.fill(x + 4, y + 5, x + 5, y + 6, c);
        g.fill(x + 6, y + 6, x + 8, y + 7, c);
    }

    /** 10×10 upload arrow + tray icon. */
    static void upload(GuiGraphicsExtractor g, int x, int y, int c) {
        // Arrow pointing up.
        g.fill(x + 4, y + 1, x + 6, y + 7, c);
        g.fill(x + 3, y + 2, x + 7, y + 3, c);
        g.fill(x + 2, y + 3, x + 8, y + 4, c);
        // Tray.
        g.fill(x + 1, y + 7, x + 2, y + 9, c);
        g.fill(x + 8, y + 7, x + 9, y + 9, c);
        g.fill(x + 1, y + 8, x + 9, y + 10, c);
    }

    /** 10×10 trash can icon for Delete button. */
    static void trash(GuiGraphicsExtractor g, int x, int y, int c) {
        // Lid + handle.
        g.fill(x + 3, y, x + 7, y + 1, c);
        g.fill(x + 1, y + 1, x + 9, y + 2, c);
        // Can outline + slats.
        g.fill(x + 2, y + 3, x + 3, y + 9, c);
        g.fill(x + 7, y + 3, x + 8, y + 9, c);
        g.fill(x + 2, y + 9, x + 8, y + 10, c);
        g.fill(x + 4, y + 4, x + 5, y + 8, c);
        g.fill(x + 5, y + 4, x + 6, y + 8, c);
    }

    /** 10×10 warning exclamation mark for delete confirmation. */
    static void warning(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 4, y + 1, x + 6, y + 6, c);
        g.fill(x + 4, y + 8, x + 6, y + 10, c);
        g.outline(x + 1, y, 8, 10, (c & 0x00FFFFFF) | 0x88000000);
    }

    /** 10×10 floppy disk icon for Save button (matching WaterFrames' save icon). */
    static void floppy(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y + 1, x + 9, y + 9, c);
        g.fill(x + 8, y + 1, x + 9, y + 2, 0xFF1A3A28); // clipped corner
        // Metal shutter at top.
        g.fill(x + 3, y + 1, x + 7, y + 4, 0xFF1B3B2B);
        g.fill(x + 5, y + 2, x + 6, y + 4, c);
        // Label at bottom.
        g.fill(x + 2, y + 5, x + 8, y + 9, 0xFFE8FFF2);
        g.fill(x + 3, y + 6, x + 7, y + 7, 0xFF2E8B57);
    }

    /**
     * Draws one cell icon for the 3×3 directional pad, centered around {@code (cx, cy)}. {@code (0, 0)} draws the
     * WaterFrames center crosshair target; other values draw crisp directional arrows.
     */
    static void padCell(GuiGraphicsExtractor g, int cx, int cy, int dx, int dy, int c) {
        if (dx == 0 && dy == 0) {
            // WaterFrames center reticle.
            g.fill(cx - 5, cy - 5, cx - 2, cy - 4, c);
            g.fill(cx - 5, cy - 5, cx - 4, cy - 2, c);
            g.fill(cx + 2, cy - 5, cx + 5, cy - 4, c);
            g.fill(cx + 4, cy - 5, cx + 5, cy - 2, c);
            g.fill(cx - 5, cy + 4, cx - 2, cy + 5, c);
            g.fill(cx - 5, cy + 2, cx - 4, cy + 5, c);
            g.fill(cx + 2, cy + 4, cx + 5, cy + 5, c);
            g.fill(cx + 4, cy + 2, cx + 5, cy + 5, c);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, c);
            return;
        }
        if (dx == 0) {
            // Up (dy = -1 in screen Y) or Down (dy = +1).
            g.fill(cx - 1, cy - 4, cx + 1, cy + 5, c);
            int tip = cy + dy * 5;
            g.fill(cx - 1, tip - dy, cx + 1, tip - dy + 1, c);
            g.fill(cx - 2, tip - dy * 2, cx + 2, tip - dy * 2 + 1, c);
            g.fill(cx - 3, tip - dy * 3, cx + 3, tip - dy * 3 + 1, c);
            g.fill(cx - 4, tip - dy * 4, cx + 4, tip - dy * 4 + 1, c);
            return;
        }
        if (dy == 0) {
            // Left (dx = -1) or Right (dx = +1).
            g.fill(cx - 4, cy - 1, cx + 5, cy + 1, c);
            int tip = cx + dx * 5;
            g.fill(tip - dx, cy - 1, tip - dx + 1, cy + 1, c);
            g.fill(tip - dx * 2, cy - 2, tip - dx * 2 + 1, cy + 2, c);
            g.fill(tip - dx * 3, cy - 3, tip - dx * 3 + 1, cy + 3, c);
            g.fill(tip - dx * 4, cy - 4, tip - dx * 4 + 1, cy + 4, c);
            return;
        }
        // Diagonal arrow pointing toward (dx, dy) in screen coordinates.
        for (int i = -3; i <= 3; i++) {
            int px = cx + i * dx;
            int py = cy + i * dy;
            g.fill(px - 1, py - 1, px + 1, py + 1, c);
        }
        int tx = cx + dx * 4;
        int ty = cy + dy * 4;
        // Corner arrowhead legs.
        int x0 = dx > 0 ? tx - 4 : tx;
        int y0 = dy > 0 ? ty - 4 : ty;
        g.fill(x0, ty - (dy > 0 ? 1 : 0), x0 + 5, ty + (dy > 0 ? 1 : 2), c);
        g.fill(tx - (dx > 0 ? 1 : 0), y0, tx + (dx > 0 ? 1 : 2), y0 + 5, c);
    }
}
