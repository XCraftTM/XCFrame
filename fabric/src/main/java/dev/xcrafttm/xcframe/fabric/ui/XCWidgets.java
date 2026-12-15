package dev.xcrafttm.xcframe.fabric.ui;

import java.time.Duration;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * WaterFrames-inspired flat, pixel-bordered widgets shared across XCFrame's client screens: beveled buttons with
 * pixel icons, compact checkboxes, segmented bars, a rotation slider, a 3×3 directional move pad, a status/thumbnail
 * badge and a cyan-focused input box.
 */
final class XCWidgets {

    static final int BORDER_DARK = 0xFF0C121B;
    static final int BORDER_SOFT = 0xFF47607D;
    static final int BORDER_CYAN = 0xFF47DCE8;
    static final int FILL_SLATE = 0xFF334760;
    static final int FILL_SLATE_HOVER = 0xFF435D7C;
    static final int FILL_CONTROL = 0xFF6B737E;
    static final int FILL_CONTROL_HOVER = 0xFF7D8693;
    static final int FILL_DISABLED = 0xFF283444;
    static final int BEVEL_LIGHT = 0x30FFFFFF;
    static final int BEVEL_SHADOW = 0x45000000;

    enum Tone {
        SLATE(0xFF334760, 0xFF445E7D, 0xFFFFFFFF),
        GRAY(0xFF6B737E, 0xFF7E8794, 0xFFFFFFFF),
        AQUA(0xFF1F4E5F, 0xFF29667C, 0xFF7AF0FF),
        GOLD(0xFF57441F, 0xFF705828, 0xFFFFD27A),
        GREEN(0xFF1E5638, 0xFF277049, 0xFF7DFFB0),
        RED(0xFF5C2329, 0xFF782D35, 0xFFFF8A8A),
        DANGER(0xFF9C252C, 0xFFB82E36, 0xFFFFFFFF);

        final int normal;
        final int hover;
        final int text;

        Tone(int normal, int hover, int text) {
            this.normal = normal;
            this.hover = hover;
            this.text = text;
        }
    }

    private XCWidgets() {
    }

    static void setVisible(AbstractWidget widget, boolean visible) {
        //? if >=26.4 {
        /*widget.setVisible(visible);
        *///?} else {
        widget.visible = visible;
        //?}
    }

    /** Shared base for custom widgets so Minecraft's 26.4 render-signature change lives in one place. */
    abstract static class XCWidget extends AbstractWidget {
        protected XCWidget(int x, int y, int w, int h, Component narration) {
            super(x, y, w, h, narration);
        }

        protected final boolean hoveredOrFocused() {
            return isHovered() || isFocused();
        }

        //? if >=26.4 {
        /*@Override
        protected final void extractWidgetRenderState(GuiGraphicsExtractor g) {
            renderWidget(g, g.mouseX(), g.mouseY());
        }
        *///?} else {
        @Override
        protected final void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
            renderWidget(g, mouseX, mouseY);
        }
        //?}

        protected abstract void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY);
    }

    /** Crisp 1px-outlined flat panel with subtle top/left highlight and bottom/right shadow. */
    static void drawBevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.outline(x, y, w, h, border);
        if (w > 3 && h > 3) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, BEVEL_LIGHT);
            g.fill(x + 1, y + 1, x + 2, y + h - 1, BEVEL_LIGHT);
            g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, BEVEL_SHADOW);
            g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, BEVEL_SHADOW);
        }
    }

    /** EditBox keeping native cursor/IME behavior with WaterFrames' cyan focus outline. */
    static final class StyledEditBox extends EditBox {
        private final boolean accentBorder;

        StyledEditBox(Font font, int x, int y, int w, int h, Component narration, boolean accentBorder) {
            super(font, x, y, w, h, narration);
            this.accentBorder = accentBorder;
        }

        //? if >=26.4 {
        /*@Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g) {
            super.extractWidgetRenderState(g);
            drawAccentBorder(g);
        }
        *///?} else {
        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
            super.extractWidgetRenderState(g, mouseX, mouseY, a);
            drawAccentBorder(g);
        }
        //?}

        private void drawAccentBorder(GuiGraphicsExtractor g) {
            int border = isFocused() ? BORDER_CYAN : (accentBorder ? 0xFF3A9EB0 : BORDER_DARK);
            g.outline(getX(), getY(), width, height, border);
        }
    }

    /** Flat beveled button with optional 10×10 pixel icon and colored tone. */
    static final class FlatButton extends XCWidget {
        private final Font font;
        private final Runnable onPress;
        private Tone tone;
        private PixelIcons.@Nullable Icon icon;
        private int iconColor;

        FlatButton(Font font, int x, int y, int w, int h, Component label, Tone tone,
                   PixelIcons.@Nullable Icon icon, Runnable onPress) {
            super(x, y, w, h, label);
            this.font = font;
            this.tone = tone;
            this.icon = icon;
            this.iconColor = tone.text;
            this.onPress = onPress;
        }

        void style(Tone newTone, PixelIcons.@Nullable Icon newIcon, Component label) {
            this.tone = newTone;
            this.icon = newIcon;
            this.iconColor = newTone.text;
            setMessage(label);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (active) {
                onPress.run();
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int fill = !active ? FILL_DISABLED : (hoveredOrFocused() ? tone.hover : tone.normal);
            int border = hoveredOrFocused() && active ? BORDER_CYAN : BORDER_DARK;
            drawBevel(g, getX(), getY(), width, height, fill, border);
            int textColor = active ? tone.text : 0xFF7D8B99;
            int iconC = active ? iconColor : 0xFF7D8B99;
            String text = getMessage().getString();
            int textW = text.isEmpty() ? 0 : font.width(getMessage());
            int totalW = (icon != null ? 10 : 0) + (icon != null && textW > 0 ? 4 : 0) + textW;
            int startX = getX() + Math.max(3, (width - totalW) / 2);
            int curX = startX;
            if (icon != null) {
                icon.draw(g, curX, getY() + (height - 10) / 2, iconC);
                curX += 14;
            }
            if (textW > 0) {
                g.text(font, getMessage(), curX, getY() + (height - 8) / 2, textColor, true);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Square icon-only button (used for 14×14 width/height aspect-fit icons and compact close buttons). */
    static final class IconBoxButton extends XCWidget {
        private final PixelIcons.Icon icon;
        private final int iconSize;
        private final Tone tone;
        private final Runnable onPress;

        IconBoxButton(int x, int y, int w, int h, Component label, PixelIcons.Icon icon, int iconSize, Tone tone,
                      Runnable onPress) {
            super(x, y, w, h, label);
            this.icon = icon;
            this.iconSize = iconSize;
            this.tone = tone;
            this.onPress = onPress;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (active) {
                onPress.run();
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int fill = !active ? FILL_DISABLED : (hoveredOrFocused() ? tone.hover : tone.normal);
            int border = hoveredOrFocused() && active ? BORDER_CYAN : BORDER_DARK;
            drawBevel(g, getX(), getY(), width, height, fill, border);
            int ix = getX() + (width - iconSize) / 2;
            int iy = getY() + (height - iconSize) / 2;
            icon.draw(g, ix, iy, active ? tone.text : 0xFF7D8B99);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Tiny stacked + / - stepper button placed immediately beside a number box. */
    static final class StepButton extends XCWidget {
        private final boolean plus;
        private final Runnable onPress;

        StepButton(int x, int y, int w, int h, boolean plus, Component narration, Runnable onPress) {
            super(x, y, w, h, narration);
            this.plus = plus;
            this.onPress = onPress;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (active) {
                onPress.run();
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int fill = !active ? FILL_DISABLED : (hoveredOrFocused() ? FILL_SLATE_HOVER : FILL_SLATE);
            int border = hoveredOrFocused() && active ? BORDER_CYAN : BORDER_DARK;
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, fill);
            g.outline(getX(), getY(), width, height, border);
            int cx = getX() + width / 2;
            int cy = getY() + height / 2;
            int c = active ? (plus ? 0xFF7DFFB0 : 0xFFFF9E8A) : 0xFF6B7888;
            // Horizontal bar of + or -.
            g.fill(cx - 2, cy, cx + 3, cy + 1, c);
            if (plus) {
                g.fill(cx, cy - 2, cx + 1, cy + 3, c);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Compact WaterFrames-style checkbox: crisp dark square with pixel check + text label. */
    static final class Checkbox extends XCWidget {
        private final Font font;
        private final int checkColor;
        private final Consumer<Boolean> onChange;
        private boolean checked;

        Checkbox(Font font, int x, int y, int w, int h, Component label, boolean initial, int checkColor,
                 Consumer<Boolean> onChange) {
            super(x, y, w, h, label);
            this.font = font;
            this.checked = initial;
            this.checkColor = checkColor;
            this.onChange = onChange;
        }

        boolean checked() {
            return checked;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            checked = !checked;
            onChange.accept(checked);
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int boxY = getY() + (height - 9) / 2;
            int boxFill = checked ? 0xFF1F384F : 0xFF4A5360;
            int border = hoveredOrFocused() ? BORDER_CYAN : BORDER_DARK;
            g.fill(getX() + 1, boxY + 1, getX() + 8, boxY + 8, boxFill);
            g.outline(getX(), boxY, 9, 9, border);
            if (checked) {
                g.fill(getX() + 2, boxY + 4, getX() + 3, boxY + 6, checkColor);
                g.fill(getX() + 3, boxY + 5, getX() + 4, boxY + 7, checkColor);
                g.fill(getX() + 4, boxY + 4, getX() + 5, boxY + 6, checkColor);
                g.fill(getX() + 5, boxY + 3, getX() + 6, boxY + 5, checkColor);
                g.fill(getX() + 6, boxY + 2, getX() + 7, boxY + 4, checkColor);
            }
            int textColor = hoveredOrFocused() ? 0xFFFFFFFF : (checked ? 0xFFE6F4FF : 0xFFB8C7D6);
            g.text(font, getMessage(), getX() + 13, getY() + (height - 8) / 2, textColor, true);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** WaterFrames-style horizontal slider bar snapped to 0° / 90° / 180° / 270°. */
    static final class RotationBar extends XCWidget {
        private final Font font;
        private final IntConsumer onChange;
        private int value;

        RotationBar(Font font, int x, int y, int w, int h, int initial, Component narration, IntConsumer onChange) {
            super(x, y, w, h, narration);
            this.font = font;
            this.value = Math.clamp(initial, 0, 3);
            this.onChange = onChange;
        }

        private void pickAt(double mouseX, boolean cycleIfSame) {
            double rel = Math.clamp((mouseX - getX()) / Math.max(1, width), 0.0, 0.9999);
            int next = (int) (rel * 4);
            if (cycleIfSame && next == value) {
                next = (value + 1) % 4;
            }
            if (next != value) {
                value = next;
                onChange.accept(value);
            }
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (active) {
                pickAt(event.x(), true);
            }
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            if (active) {
                pickAt(event.x(), false);
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int trackFill = hoveredOrFocused() ? FILL_CONTROL_HOVER : FILL_CONTROL;
            int border = hoveredOrFocused() ? BORDER_CYAN : BORDER_DARK;
            drawBevel(g, getX(), getY(), width, height, trackFill, border);
            // Active progress bar + thumb notch (WaterFrames style).
            int innerW = width - 2;
            int fillW = value == 0 ? 5 : (int) Math.round(innerW * (value / 3.0));
            g.fill(getX() + 1, getY() + 1, getX() + 1 + fillW, getY() + height - 1, 0xFF2D6E85);
            int thumbX = getX() + 1 + Math.clamp((int) Math.round((innerW - 6) * (value / 3.0)), 0, innerW - 6);
            g.fill(thumbX, getY() + 1, thumbX + 6, getY() + height - 1, 0xFF56C9E0);
            g.outline(thumbX, getY() + 1, 6, height - 2, 0xFF132635);
            // Subtle tick dividers for 0 / 90 / 180 / 270.
            for (int i = 1; i < 4; i++) {
                int tx = getX() + (width * i) / 4;
                g.fill(tx, getY() + height - 4, tx + 1, getY() + height - 2, 0x66FFFFFF);
            }
            String label = (value * 90) + "°";
            g.centeredText(font, label, getX() + width / 2, getY() + (height - 8) / 2, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Crisp segmented bar (used for Fit Mode and Move Step). */
    static final class SegmentBar<T> extends XCWidget {
        private final Font font;
        private final List<T> values;
        private final Function<T, Component> labels;
        private final int activeFill;
        private final int activeText;
        private final Consumer<T> onChange;
        private int selected;

        SegmentBar(Font font, int x, int y, int w, int h, List<T> values, T initial,
                   Function<T, Component> labels, int activeFill, int activeText, Component narration,
                   Consumer<T> onChange) {
            super(x, y, w, h, narration);
            this.font = font;
            this.values = values;
            this.labels = labels;
            this.activeFill = activeFill;
            this.activeText = activeText;
            this.onChange = onChange;
            this.selected = Math.max(0, values.indexOf(initial));
        }

        private int indexAt(double mouseX) {
            double rel = Math.clamp((mouseX - getX()) / Math.max(1, width), 0.0, 0.9999);
            return (int) (rel * values.size());
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            int idx = indexAt(event.x());
            if (idx != selected) {
                selected = idx;
                onChange.accept(values.get(idx));
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int n = values.size();
            int hoverIdx = isHovered() ? indexAt(mouseX) : -1;
            drawBevel(g, getX(), getY(), width, height, FILL_CONTROL, hoveredOrFocused() ? BORDER_CYAN : BORDER_DARK);
            for (int i = 0; i < n; i++) {
                int sx0 = getX() + 1 + (i * (width - 2)) / n;
                int sx1 = getX() + 1 + ((i + 1) * (width - 2)) / n;
                boolean isSel = i == selected;
                boolean isHov = i == hoverIdx;
                if (isSel) {
                    g.fill(sx0, getY() + 1, sx1, getY() + height - 1, activeFill);
                    g.fill(sx0, getY() + 1, sx1, getY() + 2, 0x44FFFFFF);
                } else if (isHov) {
                    g.fill(sx0, getY() + 1, sx1, getY() + height - 1, FILL_CONTROL_HOVER);
                }
                if (i > 0) {
                    g.fill(sx0, getY() + 1, sx0 + 1, getY() + height - 1, BORDER_DARK);
                }
                Component text = labels.apply(values.get(i));
                int color = isSel ? activeText : (isHov ? 0xFFFFFFFF : 0xFFE0E8F0);
                g.centeredText(font, text, (sx0 + sx1) / 2, getY() + (height - 8) / 2, color);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /**
     * Iconic WaterFrames 3×3 directional pad: clicking any of the 8 outer arrow tiles nudges the frame along the
     * wall (including diagonals); clicking the center target reticle resets the offset back to {@code (0, 0)}.
     */
    static final class MovePad extends XCWidget {
        private final BiConsumer<Integer, Integer> onNudge;
        private final Runnable onReset;
        private final Function<int[], Component> tooltipFor;
        private int lastHoverCell = -1;

        MovePad(int x, int y, int size, Component narration, BiConsumer<Integer, Integer> onNudge, Runnable onReset,
                Function<int[], Component> tooltipFor) {
            super(x, y, size, size, narration);
            this.onNudge = onNudge;
            this.onReset = onReset;
            this.tooltipFor = tooltipFor;
            setTooltipDelay(Duration.ofMillis(120));
        }

        private int cellAt(double mx, double my) {
            int inner = width - 2;
            int col = Math.clamp((int) ((mx - getX() - 1) * 3 / inner), 0, 2);
            int row = Math.clamp((int) ((my - getY() - 1) * 3 / inner), 0, 2);
            return row * 3 + col;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            int cell = cellAt(event.x(), event.y());
            int dx = (cell % 3) - 1;
            int dy = 1 - (cell / 3); // top row = +1 up in wall coordinates
            if (dx == 0 && dy == 0) {
                onReset.run();
            } else {
                onNudge.accept(dx, dy);
            }
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int hover = isHovered() ? cellAt(mouseX, mouseY) : -1;
            if (hover != lastHoverCell) {
                lastHoverCell = hover;
                if (hover >= 0) {
                    int dx = (hover % 3) - 1;
                    int dy = 1 - (hover / 3);
                    setTooltip(Tooltip.create(tooltipFor.apply(new int[]{dx, dy})));
                } else {
                    setTooltip(null);
                }
            }
            // Outer steel-white frame matching WaterFrames' 3×3 pad.
            g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF283A50);
            g.outline(getX(), getY(), width, height, 0xFFA4BAD4);
            int inner = width - 2;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    int cell = row * 3 + col;
                    int x0 = getX() + 1 + (col * inner) / 3;
                    int x1 = getX() + 1 + ((col + 1) * inner) / 3;
                    int y0 = getY() + 1 + (row * inner) / 3;
                    int y1 = getY() + 1 + ((row + 1) * inner) / 3;
                    boolean isCenter = row == 1 && col == 1;
                    boolean isHov = cell == hover;
                    int bg = isHov ? 0xFF537396 : (isCenter ? 0xFF2B3F57 : 0xFF3E5571);
                    g.fill(x0, y0, x1, y1, bg);
                    // Crisp inner grid hairlines.
                    g.outline(x0, y0, x1 - x0, y1 - y0, isHov ? 0xFFFFFFFF : 0xFF223246);
                    int dx = col - 1;
                    int screenDy = row - 1; // -1 = up arrow, +1 = down arrow
                    int arrowColor = isHov ? (isCenter ? 0xFF7AF0FF : 0xFFFFFFFF)
                            : (isCenter ? 0xFF7FA4C8 : 0xFF9AB4D2);
                    PixelIcons.padCell(g, (x0 + x1) / 2, (y0 + y1) / 2, dx, screenDy, arrowColor);
                }
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /**
     * WaterFrames-style top-right status indicator beside the Image/URL box. Displays the live loaded thumbnail with
     * a green frame when ready, or a crisp green ✔ / amber ? / red X icon, plus a hover tooltip explaining status.
     */
    static final class StatusBadge extends XCWidget {
        enum Kind { READY, PENDING, INVALID }

        private Kind kind = Kind.READY;
        private @Nullable Identifier thumbnail;

        StatusBadge(int x, int y, int w, int h, Component narration) {
            super(x, y, w, h, narration);
            setTooltipDelay(Duration.ofMillis(80));
        }

        void update(Kind kind, @Nullable Identifier thumbnail, Component tooltipText) {
            this.kind = kind;
            this.thumbnail = thumbnail;
            setTooltip(Tooltip.create(tooltipText));
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            // Read-only status & preview indicator.
        }

        @Override
        protected void renderWidget(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            int border = switch (kind) {
                case READY -> 0xFF66E89C;
                case PENDING -> 0xFFFFD27A;
                case INVALID -> 0xFFFFFFFF;
            };
            int bg = switch (kind) {
                case READY -> 0xFF1F6E43;
                case PENDING -> 0xFF9A6D1D;
                case INVALID -> 0xFFC9323B;
            };
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, bg);
            g.outline(getX(), getY(), width, height, isHovered() ? BORDER_CYAN : border);
            if (kind == Kind.READY && thumbnail != null) {
                g.blit(thumbnail, getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, 0, 1, 0, 1);
                // Small green ready indicator dot in top-right corner.
                g.fill(getX() + width - 5, getY() + 2, getX() + width - 2, getY() + 5, 0xFF4CFF88);
                return;
            }
            int ix = getX() + (width - 10) / 2;
            int iy = getY() + (height - 10) / 2;
            switch (kind) {
                case READY -> PixelIcons.check(g, ix, iy, 0xFFFFFFFF);
                case PENDING -> PixelIcons.question(g, ix, iy, 0xFFFFFFFF);
                case INVALID -> PixelIcons.cross(g, ix, iy, 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
