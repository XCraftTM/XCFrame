package dev.xcrafttm.xcframe.fabric.ui;

import dev.xcrafttm.xcframe.fabric.ClientConfig;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Client options screen (also opened from Mod Menu). Saved to config/xcframe.json on close. */
public final class ConfigScreen extends XCScreen {

    private final ClientConfig config;

    public ConfigScreen(@Nullable Screen parent, ClientConfig config) {
        super(Component.translatable("xcframe.config.title"), parent, 260, 214);
        this.config = config;
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = contentWidth();
        addRenderableWidget(new XCWidgets.Checkbox(font, x, panelY + 30, w, 14,
                Component.translatable("xcframe.config.show"), config.showFrames, GREEN,
                v -> config.showFrames = v));
        addRenderableWidget(new XCWidgets.Checkbox(font, x, panelY + 48, w, 14,
                Component.translatable("xcframe.config.full_bright"), config.fullBright, GOLD,
                v -> config.fullBright = v));
        number(x + w - 72, panelY + 72, config.renderDistance, v -> config.renderDistance = v);
        number(x + w - 72, panelY + 96, config.cacheSizeMb, v -> config.cacheSizeMb = v);
        number(x + w - 72, panelY + 120, config.textureMemoryMb, v -> config.textureMemoryMb = v);
        number(x + w - 72, panelY + 144, config.maxTextureSize, v -> config.maxTextureSize = v);
        addRenderableWidget(new XCWidgets.FlatButton(font, x + w - 84, panelY + panelHeight - 30, 84, 20,
                Component.translatable("xcframe.done"), XCWidgets.Tone.GREEN, PixelIcons::check, this::onClose));
    }

    private void number(int x, int y, int value, IntConsumer setter) {
        XCWidgets.StyledEditBox box = addRenderableWidget(new XCWidgets.StyledEditBox(font, x, y, 72, 18,
                Component.empty(), false));
        box.setValue(Integer.toString(value));
        box.setResponder(text -> {
            try {
                setter.accept(Integer.parseInt(text.trim()));
            } catch (NumberFormatException ignored) {
                // Keep the last valid value.
            }
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int x = left();
        divider(graphics, panelY + 66);
        label(graphics, Component.translatable("xcframe.config.distance"), x, panelY + 77, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.cache"), x, panelY + 101, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.memory"), x, panelY + 125, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.max_texture"), x, panelY + 149, LAVENDER);
        divider(graphics, panelY + panelHeight - 36);
    }

    @Override
    public void onClose() {
        config.save();
        super.onClose();
    }
}
