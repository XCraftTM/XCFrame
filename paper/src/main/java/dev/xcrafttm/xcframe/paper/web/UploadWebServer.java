package dev.xcrafttm.xcframe.paper.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.xcrafttm.xcframe.common.protocol.packet.Hashes;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Tiny upload page for players without the mod: {@code /xcf upload} hands out a link with a random single-use token
 * (valid a few minutes); the page posts the file straight into the shared library.
 */
public final class UploadWebServer implements AutoCloseable {

    private record Token(UUID player, String playerName, long expires, long maxBytes) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final XCFramePlugin plugin;
    private final MediaLibrary library;
    private final HttpServer server;
    private final ExecutorService executor;
    private final Map<String, Token> tokens = new ConcurrentHashMap<>();
    private final byte[] favicon;

    public UploadWebServer(XCFramePlugin plugin, MediaLibrary library, String bind, int port) throws IOException {
        this.plugin = plugin;
        this.library = library;
        this.favicon = readResource("web/favicon.png");
        this.server = HttpServer.create(new InetSocketAddress(bind, port), 16);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.createContext("/favicon.png", this::favicon);
        server.createContext("/upload/", this::upload);
        server.createContext("/media/", this::media);
        server.createContext("/", exchange -> respond(exchange, 404, "text/plain", "Not found".getBytes()));
        server.start();
    }

    private byte[] readResource(String path) throws IOException {
        try (InputStream in = plugin.getResource(path)) {
            return in == null ? new byte[0] : in.readAllBytes();
        }
    }

    /** A new single-use link for the player. */
    public String createLink(Player player, long maxBytes) {
        long now = System.currentTimeMillis();
        tokens.values().removeIf(t -> t.expires() < now);
        tokens.entrySet().removeIf(e -> e.getValue().player().equals(player.getUniqueId()));
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long expires = now + plugin.config().tokenMinutes() * 60_000L;
        tokens.put(token, new Token(player.getUniqueId(), player.getName(), expires, maxBytes));
        return plugin.config().webPublicUrl() + "/upload/" + token;
    }

    private void favicon(HttpExchange exchange) throws IOException {
        respond(exchange, 200, "image/png", favicon);
    }

    /** Optional direct HTTP media serving for modded clients (immutable content-addressed by SHA-256). */
    private void media(HttpExchange exchange) throws IOException {
        if (!plugin.config().webServeMedia()) {
            respond(exchange, 404, "text/plain", "Not found".getBytes());
            return;
        }
        String method = exchange.getRequestMethod();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            respond(exchange, 405, "text/plain", "Method not allowed".getBytes());
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String hash = path.startsWith("/media/") ? path.substring("/media/".length()) : "";
        if (!Hashes.isValid(hash)) {
            respond(exchange, 404, "text/plain", "Not found".getBytes());
            return;
        }
        MediaInfo info = library.byHash(hash);
        if (info == null) {
            respond(exchange, 404, "text/plain", "Not found".getBytes());
            return;
        }
        byte[] data;
        try {
            data = library.read(info);
        } catch (IOException e) {
            respond(exchange, 404, "text/plain", "Not found".getBytes());
            return;
        }
        String contentType = switch (info.type()) {
            case PNG -> "image/png";
            case JPEG -> "image/jpeg";
            case GIF -> "image/gif";
        };
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set("Cache-Control", "public, max-age=31536000, immutable");
        if (method.equals("HEAD")) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(200, data.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(data);
        }
    }

    private void upload(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String token = path.startsWith("/upload/") ? path.substring("/upload/".length()) : "";
        Token entry = tokens.get(token);
        boolean valid = entry != null && entry.expires() >= System.currentTimeMillis();
        String method = exchange.getRequestMethod();
        if (method.equals("GET")) {
            String html = valid ? UploadPage.form(plugin.messages(), entry.maxBytes())
                    : UploadPage.expired(plugin.messages());
            respond(exchange, valid ? 200 : 410, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (!method.equals("POST")) {
            respond(exchange, 405, "text/plain", "Method not allowed".getBytes());
            return;
        }
        if (!valid || tokens.remove(token) == null) {
            json(exchange, 410, false, plugin.messages().plain("web.expired-title"), "");
            return;
        }
        String rawName = exchange.getRequestHeaders().getFirst("X-File-Name");
        String fileName = "upload";
        if (rawName != null) {
            try {
                fileName = URLDecoder.decode(rawName, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
                // Malformed percent-encoding; keep the default name.
            }
        }
        byte[] data;
        try {
            data = readLimited(exchange.getRequestBody(), entry.maxBytes());
        } catch (IOException e) {
            json(exchange, 413, false, plugin.messages().plain("upload.too-big",
                    Messages.arg("max", entry.maxBytes() / 1024 / 1024)), "");
            return;
        }
        MediaInfo media;
        try {
            media = library.importBytes(data, fileName, entry.player(), entry.playerName()).get(2, TimeUnit.MINUTES);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            json(exchange, 422, false, plugin.messages().plain("upload.failed",
                    Messages.arg("reason", cause.getMessage())), "");
            return;
        } catch (InterruptedException | TimeoutException e) {
            json(exchange, 500, false, plugin.messages().plain("upload.failed", Messages.arg("reason", "timeout")),
                    "");
            return;
        }
        MediaInfo done = media;
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(entry.player());
            if (player != null) {
                player.sendMessage(plugin.messages().component("upload.done-chat", Messages.arg("name", done.name()))
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand("/xcf place " + done.name())));
            }
        });
        json(exchange, 200, true, plugin.messages().plain("upload.done", Messages.arg("name", media.name())),
                media.name());
    }

    private static byte[] readLimited(InputStream body, long maxBytes) throws IOException {
        try (InputStream in = body) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("too large");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static void json(HttpExchange exchange, int status, boolean ok, String message, String name)
            throws IOException {
        String body = "{\"ok\":" + ok + ",\"message\":\"" + escape(message) + "\",\"name\":\"" + escape(name) + "\"}";
        respond(exchange, status, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    static String escape(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '<' -> b.append("\\u003c");
                case '\n' -> b.append("\\n");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.toString();
    }

    private static void respond(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            if (body.length > 0) {
                out.write(body);
            }
        }
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
