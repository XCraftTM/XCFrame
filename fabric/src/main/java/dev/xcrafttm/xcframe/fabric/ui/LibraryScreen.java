package dev.xcrafttm.xcframe.fabric.ui;

import dev.xcrafttm.xcframe.common.protocol.packet.LibraryListPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryRequestPacket;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Picks an entry from the server's shared library (names come from {@code library_list}). */
public final class LibraryScreen extends XCScreen {

    private static final int PER_PAGE = 7;
    /** Every entry seen this session by name, so the editor can preview a typed name. */
    private static final Map<String, LibraryListPacket.Entry> KNOWN = new ConcurrentHashMap<>();

    private final Consumer<String> onPick;
    private List<LibraryListPacket.Entry> entries = new ArrayList<>();
    private final List<Button> entryButtons = new ArrayList<>();
    private EditBox search;
    private Button prev;
    private Button next;
    private int page;
    private boolean loading = true;

    public LibraryScreen(@Nullable Screen parent, Consumer<String> onPick) {
        super(Component.translatable("xcframe.library.title"), parent, 240, 280);
        this.onPick = onPick;
    }

    public static LibraryListPacket.@Nullable Entry known(String name) {
        return KNOWN.get(name.toLowerCase(Locale.ROOT));
    }

    public static void remember(LibraryListPacket packet) {
        packet.entries().forEach(e -> KNOWN.put(e.name(), e));
    }

    public static void requestKnown() {
        XCFrameClient.get().network().send(new LibraryRequestPacket(""));
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = panelWidth - 2 * PAD;
        String old = search == null ? "" : search.getValue();
        search = addRenderableWidget(new EditBox(font, x, row(0), w, 20, Component.translatable("xcframe.library.search")));
        search.setHint(Component.translatable("xcframe.library.search"));
        search.setValue(old);
        search.setResponder(value -> request());
        entryButtons.clear();
        for (int i = 0; i < PER_PAGE; i++) {
            int index = i;
            Button button = Button.builder(Component.empty(), b -> pick(index))
                    .bounds(x, row(1) + i * 24, w, 20).build();
            entryButtons.add(addRenderableWidget(button));
        }
        int bottom = panelY + panelHeight - 30;
        prev = addRenderableWidget(Button.builder(Component.literal("«"), b -> turn(-1)).bounds(x, bottom, 30, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal("»"), b -> turn(1)).bounds(x + 34, bottom, 30, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("xcframe.back"), b -> onClose())
                .bounds(x + w - 70, bottom, 70, 20).build());
        refreshButtons();
        if (entries.isEmpty()) {
            request();
        }
    }

    private void request() {
        loading = true;
        XCFrameClient.get().network().send(new LibraryRequestPacket(search.getValue().trim()));
    }

    public void onList(LibraryListPacket packet) {
        entries = new ArrayList<>(packet.entries());
        loading = false;
        page = 0;
        refreshButtons();
    }

    private void turn(int delta) {
        page = Math.max(0, Math.min(pages() - 1, page + delta));
        refreshButtons();
    }

    private int pages() {
        return Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private void refreshButtons() {
        for (int i = 0; i < entryButtons.size(); i++) {
            int index = page * PER_PAGE + i;
            Button button = entryButtons.get(i);
            if (index < entries.size()) {
                LibraryListPacket.Entry e = entries.get(index);
                button.setMessage(Component.literal(e.name() + "  ")
                        .append(Component.literal(e.width() + "×" + e.height() + " " + e.type().name())
                                .withColor(LAVENDER & 0xFFFFFF)));
                button.visible = true;
            } else {
                button.visible = false;
            }
        }
        if (prev != null) {
            prev.active = page > 0;
            next.active = page + 1 < pages();
        }
    }

    private void pick(int slot) {
        int index = page * PER_PAGE + slot;
        if (index < entries.size()) {
            onPick.accept(entries.get(index).name());
            onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int bottom = panelY + panelHeight - 30;
        Component info = loading ? Component.translatable("xcframe.loading")
                : entries.isEmpty() ? Component.translatable("xcframe.library.empty")
                : Component.translatable("xcframe.library.page", page + 1, pages());
        label(graphics, info, left() + 70, bottom + 6, loading ? LIGHT_AQUA : GOLD);
    }
}
