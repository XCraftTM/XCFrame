package dev.xcrafttm.xcframe.paper;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.paper.command.XCFrameCommand;
import dev.xcrafttm.xcframe.paper.config.PluginConfig;
import dev.xcrafttm.xcframe.paper.fallback.FallbackLoader;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.media.MediaProcessor;
import dev.xcrafttm.xcframe.paper.media.UrlFetcher;
import dev.xcrafttm.xcframe.paper.net.ClientRequests;
import dev.xcrafttm.xcframe.paper.net.MediaSender;
import dev.xcrafttm.xcframe.paper.net.Network;
import dev.xcrafttm.xcframe.paper.net.SessionManager;
import dev.xcrafttm.xcframe.paper.storage.Database;
import dev.xcrafttm.xcframe.paper.storage.FrameStore;
import dev.xcrafttm.xcframe.paper.storage.MediaStore;
import dev.xcrafttm.xcframe.paper.sync.FrameViewer;
import dev.xcrafttm.xcframe.paper.sync.HdViewer;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import dev.xcrafttm.xcframe.paper.text.Messages;
import dev.xcrafttm.xcframe.paper.ui.FrameEditDialog;
import dev.xcrafttm.xcframe.paper.upload.UploadManager;
import dev.xcrafttm.xcframe.paper.wand.Wand;
import dev.xcrafttm.xcframe.paper.web.UploadWebServer;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

public final class XCFramePlugin extends JavaPlugin {

    private PluginConfig config;
    private Messages messages;
    private Database database;
    private MediaLibrary library;
    private FrameManager frames;
    private Network network;
    private SessionManager sessions;
    private ViewTracker tracker;
    private FrameEditDialog editDialog;
    private @Nullable UploadWebServer web;
    private @Nullable FrameViewer fallback;

    @Override
    public void onEnable() {
        registerWebPReader();
        saveDefaultConfig();
        config = PluginConfig.load(getConfig());
        messages = Messages.load(this, config.language(), getLogger());
        try {
            Path data = getDataFolder().toPath();
            database = new Database(data.resolve("xcframe.db"), getLogger());
            library = new MediaLibrary(data.resolve("media"), new MediaStore(database),
                    MediaProcessor.Settings.of(config), fetcher());
            frames = new FrameManager(new FrameStore(database));
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not open the XCFrame database, disabling", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        network = new Network(this);
        sessions = new SessionManager(this, network);
        tracker = new ViewTracker(frames, library, sessions, new HdViewer(network, library),
                () -> config.viewDistance());
        sessions.tracker(tracker);
        FrameService service = new FrameService(this, frames, library, tracker);
        Wand wand = new Wand(this);
        editDialog = new FrameEditDialog(this, sessions, frames, service, library, wand);
        MediaSender sender = new MediaSender(this, network, sessions, library, () -> config.sendRateKib());
        UploadManager uploads = new UploadManager(this, network, sessions, library);
        ClientRequests requests = new ClientRequests(this, network, sessions, frames, service, library);

        network.on(Packets.HELLO, sessions::onHello);
        network.onMismatch(sessions::onMismatch);
        network.on(Packets.MEDIA_REQUEST, (player, packet) -> sender.request(player, packet.hash()));
        network.on(Packets.UPLOAD_BEGIN, uploads::begin);
        network.on(Packets.UPLOAD_CHUNK, uploads::chunk);
        network.on(Packets.UPLOAD_END, uploads::end);
        network.on(Packets.FRAME_EDIT, requests::edit);
        network.on(Packets.LIBRARY_REQUEST, requests::library);
        network.register();

        var pm = getServer().getPluginManager();
        pm.registerEvents(sessions, this);
        pm.registerEvents(wand, this);
        pm.registerEvents(uploads, this);
        pm.registerEvents(requests, this);
        pm.registerEvents(editDialog, this);
        getServer().getScheduler().runTaskTimer(this, sender::tick, 1, 1);

        XCFrameCommand command = new XCFrameCommand(this, service, frames, library, wand, editDialog);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar()
                .register(command.build(), "Images and GIFs on walls", List.of("image", "img")));

        startFallback();
        startWeb();
        sessions.startAll();

        getSLF4JLogger().info("{} {} enabled (protocol {}): {} frames, {} media files",
                XCFrameConstants.NAME, getPluginMeta().getVersion(), XCFrameConstants.PROTOCOL_VERSION,
                frames.size(), library.size());
    }

    /** Registers the bundled TwelveMonkeys WebP reader explicitly (Paper's plugin classloader is invisible to ImageIO). */
    private void registerWebPReader() {
        try {
            IIORegistry registry = IIORegistry.getDefaultInstance();
            if (registry.getServiceProviderByClass(WebPImageReaderSpi.class) == null) {
                registry.registerServiceProvider(new WebPImageReaderSpi(), ImageReaderSpi.class);
            }
        } catch (Throwable e) {
            getLogger().log(Level.WARNING, "Could not register WebP image reader", e);
        }
    }

    private UrlFetcher fetcher() {
        return new UrlFetcher(config.allowedDomains(), config.urlMaxRedirects(), config.urlTimeoutSeconds(),
                getPluginMeta().getVersion());
    }

    private void startFallback() {
        closeFallback();
        if (config.fallbackEnabled()) {
            fallback = FallbackLoader.load(this, frames, library, editDialog::onEntityShiftRightClick);
        }
        tracker.fallback(fallback);
    }

    private void closeFallback() {
        if (fallback instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Closing the map fallback failed", e);
            }
        }
        fallback = null;
    }

    private void startWeb() {
        if (web != null) {
            web.close();
            web = null;
        }
        if (!config.webEnabled()) {
            return;
        }
        try {
            web = new UploadWebServer(this, library, config.webBind(), config.webPort());
            getLogger().info("Upload page listening on " + config.webBind() + ":" + config.webPort());
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not start the upload page on port " + config.webPort(), e);
        }
    }

    /** /xcf reload: config, messages, limits, fallback and web server. */
    public void reload() {
        boolean webChanged;
        reloadConfig();
        PluginConfig old = config;
        config = PluginConfig.load(getConfig());
        messages = Messages.load(this, config.language(), getLogger());
        library.reconfigure(MediaProcessor.Settings.of(config), fetcher());
        webChanged = old.webEnabled() != config.webEnabled() || old.webPort() != config.webPort()
                || !old.webBind().equals(config.webBind());
        if (webChanged) {
            startWeb();
        }
        if (old.fallbackEnabled() != config.fallbackEnabled() || old.dithering() != config.dithering()
                || old.fallbackGifMaxFrames() != config.fallbackGifMaxFrames()) {
            Bukkit.getOnlinePlayers().forEach(tracker::clear);
            startFallback();
        }
        sessions.resendWelcomeAll();
        tracker.resyncAll();
    }

    @Override
    public void onDisable() {
        runQuietly("clearing views", () -> {
            if (tracker != null) {
                Bukkit.getOnlinePlayers().forEach(tracker::clear);
            }
        });
        closeFallback();
        runQuietly("unregistering channels", () -> {
            if (network != null) {
                network.unregister();
            }
        });
        runQuietly("stopping upload web server", () -> {
            if (web != null) {
                web.close();
            }
        });
        runQuietly("closing media library", () -> {
            if (library != null) {
                library.close();
            }
        });
        runQuietly("closing database", () -> {
            if (database != null) {
                database.close();
            }
        });
        getSLF4JLogger().info("{} disabled", XCFrameConstants.NAME);
    }

    private void runQuietly(String action, Runnable task) {
        try {
            task.run();
        } catch (Throwable e) {
            getLogger().log(Level.WARNING, "Failed while " + action, e);
        }
    }

    public PluginConfig config() {
        return config;
    }

    public Messages messages() {
        return messages;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public @Nullable UploadWebServer web() {
        return web;
    }
}
