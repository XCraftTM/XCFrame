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
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Picks an entry from the server's shared library (names come from {@code library_list}). */
public final class LibraryScreen extends XCScreen {

    private static final int PER_PAGE = 7;
    private static final long SEARCH_DEBOUNCE_MS = 250;
    /** Every entry seen this session by name, so the editor can preview a typed name. */
    private static final Map<String, LibraryListPacket.Entry> KNOWN = new ConcurrentHashMap<>();

    private final Consumer<String> onPick;
    private List<LibraryListPacket.Entry> entries = new ArrayList<>();
    private final List<XCWidgets.FlatButton> entryButtons = new ArrayList<>();
    private XCWidgets.StyledEditBox search;
    private XCWidgets.FlatButton prev;
    private XCWidgets.FlatButton next;
    private int page;
    private boolean loading = true;
    private long searchDueAt;

    public LibraryScreen(@Nullable Screen parent, Consumer<String> onPick) {
        super(Component.translatable("xcframe.library.title"), parent, 268, 252);
        this.onPick = onPick;
    }

    public static LibraryListPacket.@Nullable Entry known(String name) {
        return KNOWN.get(name.toLowerCase(Locale.ROOT));
    }

    public static void remember(LibraryListPacket packet) {
        packet.entries().forEach(e -> KNOWN.put(e.name(), e));
    }

    public static void clearKnown() {
        KNOWN.clear();
    }

    public static void requestKnown() {
        XCFrameClient.get().network().send(new LibraryRequestPacket(""));
    }

    @Override
    protected void init() {
        super.init();
        int x = left();
        int w = contentWidth();
        String old = search == null ? "" : search.getValue();
        search = addRenderableWidget(new XCWidgets.StyledEditBox(font, x, panelY + 28, w, 20,
                Component.translatable("xcframe.library.search"), true));
        search.setHint(Component.translatable("xcframe.library.search"));
        search.setValue(old);
        search.setResponder(value -> {
            loading = true;
            searchDueAt = System.currentTimeMillis() + SEARCH_DEBOUNCE_MS;
        });
        entryButtons.clear();
        for (int i = 0; i < PER_PAGE; i++) {
            int index = i;
            XCWidgets.FlatButton button = new XCWidgets.FlatButton(font, x, panelY + 54 + i * 22, w, 20,
                    Component.empty(), XCWidgets.Tone.SLATE, PixelIcons::gallery, () -> pick(index));
            entryButtons.add(addRenderableWidget(button));
        }
        int bottom = panelY + panelHeight - 30;
        prev = addRenderableWidget(new XCWidgets.FlatButton(font, x, bottom, 28, 20,
                Component.literal("«"), XCWidgets.Tone.AQUA, null, () -> turn(-1)));
        next = addRenderableWidget(new XCWidgets.FlatButton(font, x + 32, bottom, 28, 20,
                Component.literal("»"), XCWidgets.Tone.AQUA, null, () -> turn(1)));
        addRenderableWidget(new XCWidgets.FlatButton(font, x + w - 70, bottom, 70, 20,
                Component.translatable("xcframe.back"), XCWidgets.Tone.SLATE, null, this::onClose));
        refreshButtons();
        if (entries.isEmpty()) {
            request();
        }
    }

    private void request() {
        searchDueAt = 0;
        loading = true;
        XCFrameClient.get().network().send(new LibraryRequestPacket(search.getValue().trim()));
    }

    @Override
    public void tick() {
        super.tick();
        if (searchDueAt > 0 && System.currentTimeMillis() >= searchDueAt) {
            request();
        }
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
            XCWidgets.FlatButton button = entryButtons.get(i);
            if (index < entries.size()) {
                LibraryListPacket.Entry e = entries.get(index);
                int typeColor = e.type().animated() ? GOLD : LAVENDER;
                button.setMessage(Component.literal(e.name() + "  ")
                        .append(colored(Component.literal(e.width() + "×" + e.height() + " "), LIGHT_AQUA))
                        .append(colored(Component.literal(e.type().name()), typeColor)));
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
        divider(graphics, bottom - 6);
        Component info = loading ? Component.translatable("xcframe.loading")
                : entries.isEmpty() ? Component.translatable("xcframe.library.empty")
                : Component.translatable("xcframe.library.page", page + 1, pages());
        graphics.centeredText(font, info, panelX + panelWidth / 2 - 4, bottom + 6, loading ? LIGHT_AQUA : GOLD);
    }
}
