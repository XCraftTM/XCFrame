package dev.xcrafttm.xcframe.fabric.ui;

import dev.xcrafttm.xcframe.fabric.ClientConfig;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Plain options screen (also opened from Mod Menu). Saved to config/xcframe.json on "Done". */
public final class ConfigScreen extends XCScreen {

    private final ClientConfig config;

    public ConfigScreen(@Nullable Screen parent, ClientConfig config) {
        super(Component.translatable("xcframe.config.title"), parent, 250, 236);
        this.config = config;
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = panelWidth - 2 * PAD;
        addRenderableWidget(CycleButton.onOffBuilder(config.showFrames)
                .create(x, row(0), w, 20, Component.translatable("xcframe.config.show"),
                        (b, v) -> config.showFrames = v));
        addRenderableWidget(CycleButton.onOffBuilder(config.fullBright)
                .create(x, row(1), w, 20, Component.translatable("xcframe.config.full_bright"),
                        (b, v) -> config.fullBright = v));
        number(x + 150, row(2) + 1, config.renderDistance, v -> config.renderDistance = v);
        number(x + 150, row(3) + 1, config.cacheSizeMb, v -> config.cacheSizeMb = v);
        number(x + 150, row(4) + 1, config.textureMemoryMb, v -> config.textureMemoryMb = v);
        number(x + 150, row(5) + 1, config.maxTextureSize, v -> config.maxTextureSize = v);
        addRenderableWidget(Button.builder(Component.translatable("xcframe.done"), b -> onClose())
                .bounds(x, panelY + panelHeight - 30, 100, 20).build());
    }

    private void number(int x, int y, int value, IntConsumer setter) {
        EditBox box = addRenderableWidget(new EditBox(font, x, y, 70, 18, Component.empty()));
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
        label(graphics, Component.translatable("xcframe.config.distance"), x, row(2) + 6, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.cache"), x, row(3) + 6, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.memory"), x, row(4) + 6, LAVENDER);
        label(graphics, Component.translatable("xcframe.config.max_texture"), x, row(5) + 6, LAVENDER);
    }

    @Override
    public void onClose() {
        config.save();
        super.onClose();
    }
}
