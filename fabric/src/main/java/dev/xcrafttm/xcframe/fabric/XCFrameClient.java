package dev.xcrafttm.xcframe.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.packet.HelloPacket;
import dev.xcrafttm.xcframe.fabric.media.MediaCache;
import dev.xcrafttm.xcframe.fabric.media.MediaManager;
import dev.xcrafttm.xcframe.fabric.net.ClientNetwork;
import dev.xcrafttm.xcframe.fabric.net.XCPayload;
import dev.xcrafttm.xcframe.fabric.render.FrameRenderer;
import dev.xcrafttm.xcframe.fabric.state.FrameStore;
import dev.xcrafttm.xcframe.fabric.state.ServerInfo;
import dev.xcrafttm.xcframe.fabric.ui.ConfigScreen;
import dev.xcrafttm.xcframe.fabric.ui.EditScreen;
import dev.xcrafttm.xcframe.fabric.ui.LibraryScreen;
import dev.xcrafttm.xcframe.fabric.ui.UploadScreen;
import dev.xcrafttm.xcframe.fabric.upload.ClientUploads;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class XCFrameClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger(XCFrameConstants.NAME);

    private static XCFrameClient instance;

    private ClientConfig config;
    private ClientNetwork network;
    private final FrameStore frames = new FrameStore();
    private final ServerInfo server = new ServerInfo();
    private MediaManager media;
    private FrameRenderer renderer;
    private ClientUploads uploads;
    private static final int MAX_HELLO_ATTEMPTS = 8;
    private static final long HELLO_RETRY_MS = 1000;

    private String version = "unknown";
    private boolean joined;
    /** The connection the current handshake belongs to. */
    private net.minecraft.client.multiplayer.@org.jspecify.annotations.Nullable ClientPacketListener connection;
    private int helloAttempts;
    private long nextHelloAt;
    private KeyMapping uploadKey;
    private KeyMapping toggleKey;

    public static XCFrameClient get() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        version = FabricLoader.getInstance().getModContainer(XCFrameConstants.NAMESPACE)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        config = ClientConfig.load();

        AtomicInteger threads = new AtomicInteger();
        ExecutorService workers = Executors.newFixedThreadPool(2, r -> {
            Thread thread = new Thread(r, "XCFrame-Worker-" + threads.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        network = new ClientNetwork();
        network.register();
        MediaCache cache = new MediaCache(FabricLoader.getInstance().getGameDir().resolve("xcframe-cache"),
                () -> config.cacheSizeMb, workers);
        media = new MediaManager(network, cache, server, config, workers);
        renderer = new FrameRenderer(frames, media, server, config);
        uploads = new ClientUploads(network, server, workers);

        registerHandlers();
        registerEvents();
        registerKeysAndCommands();
        FrameInteraction.register(this);

        LOGGER.info("{} {} loaded (protocol {})", XCFrameConstants.NAME, version, XCFrameConstants.PROTOCOL_VERSION);
    }

    private void registerHandlers() {
        network.on(Packets.WELCOME, packet -> {
            server.welcome(packet);
            LOGGER.info("XCFrame is active on this server (uploads {})",
                    packet.uploadsAllowed() ? "allowed" : "not allowed");
        });
        network.on(Packets.FRAME_SYNC, packet -> {
            frames.replace(packet.world(), packet.frames());
            LOGGER.info("Received {} frames for {}", packet.frames().size(), packet.world());
        });
        network.on(Packets.FRAME_ADD, packet -> {
            frames.put(packet.frame());
            LOGGER.debug("Frame added: {}", packet.frame().id());
        });
        network.on(Packets.FRAME_UPDATE, packet -> frames.put(packet.frame()));
        network.on(Packets.FRAME_REMOVE, packet -> frames.remove(packet.id()));
        network.on(Packets.MEDIA_CHUNK, media::onChunk);
        network.on(Packets.UPLOAD_RESULT, uploads::onResult);
        network.on(Packets.EDIT_RESULT, packet -> {
            if (Minecraft.getInstance().gui.screen() instanceof EditScreen screen) {
                screen.onResult(packet);
            } else if (!packet.ok()) {
                message(Component.literal(packet.message()).withStyle(ChatFormatting.RED));
            }
        });
        network.on(Packets.LIBRARY_LIST, packet -> {
            LibraryScreen.remember(packet);
            if (Minecraft.getInstance().gui.screen() instanceof LibraryScreen screen) {
                screen.onList(packet);
            }
        });
        network.onMismatch(remote -> message(Component.translatable(
                remote < XCFrameConstants.PROTOCOL_VERSION ? "xcframe.protocol.server_older"
                        : "xcframe.protocol.server_newer", remote, XCFrameConstants.PROTOCOL_VERSION)
                .withStyle(ChatFormatting.GOLD)));
    }

    private void registerEvents() {
        // Queue both JOIN and DISCONNECT on the main client thread so a queued DISCONNECT reset can never run after
        // a fast rejoin's JOIN, and reset state on every JOIN (covers proxy switches / re-configuration too).
        // Waiting until the next END_CLIENT_TICK ensures Fabric's initial minecraft:register reaches Paper first.
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> client.execute(() -> {
            reset();
            connection = listener;
            joined = true;
        }));
        // Fabric can report the old connection's DISCONNECT late, after the next server was joined. Only reset for
        // the connection we are on, otherwise the stale reset would cancel the new handshake (hello never sent).
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
            if (connection == null || connection == listener) {
                reset();
                connection = null;
            } else {
                LOGGER.debug("Ignoring late disconnect of a previous connection");
            }
        }));
        // If the server registers xcframe:hello later (e.g. proxy transfer or plugin reload), re-arm the handshake.
        Identifier helloChannel = XCPayload.type(Packets.HELLO).id();
        ServerboundPlayChannelEvents.REGISTER.register((handler, sender, client, channels) -> {
            if (channels.contains(helloChannel)) {
                client.execute(() -> {
                    if (!server.active()) {
                        joined = true;
                        helloAttempts = 0;
                        nextHelloAt = 0;
                    }
                });
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (joined && !server.active() && helloAttempts < MAX_HELLO_ATTEMPTS
                    && System.currentTimeMillis() >= nextHelloAt && network.canSend(Packets.HELLO)) {
                trySendHello();
            }
            media.tick();
            uploads.tick();
            while (uploadKey.consumeClick()) {
                openUpload();
            }
            while (toggleKey.consumeClick()) {
                config.showFrames = !config.showFrames;
                config.save();
                if (client.player != null) {
                    client.player.sendOverlayMessage(Component.translatable(config.showFrames
                            ? "xcframe.toggle.on" : "xcframe.toggle.off").withStyle(ChatFormatting.AQUA));
                }
            }
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(renderer::render);
    }

    private void registerKeysAndCommands() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(XCFrameConstants.NAMESPACE, "main"));
        uploadKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.xcframe.upload",
                InputConstants.KEY_U, category));
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.xcframe.toggle",
                InputConstants.UNKNOWN.getValue(), category));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("xcfclient")
                        .then(ClientCommands.literal("upload").executes(ctx -> {
                            Minecraft.getInstance().execute(this::openUpload);
                            return 1;
                        }))
                        .then(ClientCommands.literal("config").executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            mc.execute(() -> mc.gui.setScreen(new ConfigScreen(null, config)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("status").executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.translatable("xcframe.status",
                                    server.active() ? Component.translatable("xcframe.status.active")
                                            : Component.translatable("xcframe.status.inactive"),
                                    frames.size(), media.loadedCount(), media.usedBytes() / 1024 / 1024)
                                    .withStyle(ChatFormatting.AQUA));
                            return 1;
                        }))));
    }

    private void trySendHello() {
        if (server.active() || !network.canSend(Packets.HELLO)) {
            return;
        }
        helloAttempts++;
        nextHelloAt = System.currentTimeMillis() + HELLO_RETRY_MS;
        if (helloAttempts == 1) {
            LOGGER.info("Server supports XCFrame, sending hello (receiving {} XCFrame channels)",
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.getReceived().stream()
                            .filter(id -> id.getNamespace().equals(XCFrameConstants.NAMESPACE)).count());
        } else {
            LOGGER.debug("Retrying XCFrame hello (attempt {}/{})", helloAttempts, MAX_HELLO_ATTEMPTS);
        }
        server.helloSent(true);
        network.send(new HelloPacket(version, config.maxTextureSize));
    }

    private void reset() {
        joined = false;
        helloAttempts = 0;
        nextHelloAt = 0;
        frames.clear();
        server.reset();
        media.clear();
        uploads.reset();
        LibraryScreen.clearKnown();
    }

    public void openUpload() {
        Minecraft mc = Minecraft.getInstance();
        if (!server.active()) {
            message(Component.translatable("xcframe.not_active").withStyle(ChatFormatting.GOLD));
            return;
        }
        mc.gui.setScreen(new UploadScreen(mc.gui.screen(), null));
    }

    public static void message(Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("XCFrame » ").withStyle(ChatFormatting.AQUA).append(text));
        }
    }

    public ClientConfig config() {
        return config;
    }

    public ClientNetwork network() {
        return network;
    }

    public FrameStore frames() {
        return frames;
    }

    public ServerInfo server() {
        return server;
    }

    public MediaManager media() {
        return media;
    }

    public FrameRenderer renderer() {
        return renderer;
    }

    public ClientUploads uploads() {
        return uploads;
    }
}
