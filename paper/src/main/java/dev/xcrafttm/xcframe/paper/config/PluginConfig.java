package dev.xcrafttm.xcframe.paper.config;

import dev.xcrafttm.xcframe.common.model.FitMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed view of config.yml. Rebuilt on every reload. */
public record PluginConfig(
        String language,
        int maxPixelSize,
        long maxFileBytes,
        int maxSourcePixelSize,
        Set<String> allowedFormats,
        int gifMaxPixelSize,
        int gifMaxFrames,
        long gifMaxTotalPixels,
        List<String> allowedDomains,
        int urlTimeoutSeconds,
        int urlMaxRedirects,
        long handshakeTimeoutMs,
        int sendRateKib,
        double viewDistance,
        double defaultWidth,
        FitMode defaultFit,
        double reach,
        int uploadsPerMinute,
        boolean webEnabled,
        String webBind,
        int webPort,
        String webPublicUrl,
        int tokenMinutes,
        boolean webServeMedia,
        boolean fallbackEnabled,
        boolean dithering,
        int fallbackGifMaxFrames,
        Map<String, Limits> limits
) {

    private static final long MIB = 1024L * 1024L;

    public static PluginConfig load(FileConfiguration c) {
        Map<String, Limits> limits = new LinkedHashMap<>();
        ConfigurationSection section = c.getConfigurationSection("limits");
        if (section != null) {
            for (String group : section.getKeys(false)) {
                ConfigurationSection g = section.getConfigurationSection(group);
                if (g != null) {
                    limits.put(group.toLowerCase(Locale.ROOT), new Limits(
                            g.getInt("max-frames", 20),
                            g.getDouble("max-width", 16),
                            g.getDouble("max-height", 16),
                            (long) (g.getDouble("max-file-size-mb", 8) * MIB)));
                }
            }
        }
        limits.putIfAbsent("default", new Limits(20, 16, 16, 8 * MIB));
        FitMode fit;
        try {
            fit = FitMode.parse(c.getString("placement.default-fit", "fit"));
        } catch (IllegalArgumentException e) {
            fit = FitMode.FIT;
        }
        String publicUrl = c.getString("web.public-url", "http://localhost:8765");
        while (publicUrl.endsWith("/")) {
            publicUrl = publicUrl.substring(0, publicUrl.length() - 1);
        }
        return new PluginConfig(
                c.getString("language", "en").toLowerCase(Locale.ROOT),
                clamp(c.getInt("media.max-pixel-size", 4096), 128, 8192),
                (long) (c.getDouble("media.max-file-size-mb", 16) * MIB),
                clamp(c.getInt("media.max-source-pixel-size", 8192), 256, 32768),
                c.getStringList("media.allowed-formats").stream()
                        .map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet()),
                clamp(c.getInt("media.gif.max-pixel-size", 1024), 64, 4096),
                clamp(c.getInt("media.gif.max-frames", 300), 1, 5000),
                Math.max(1_000_000L, c.getLong("media.gif.max-total-pixels", 40_000_000L)),
                c.getStringList("url.allowed-domains").stream()
                        .map(s -> s.toLowerCase(Locale.ROOT).trim()).filter(s -> !s.isEmpty()).toList(),
                clamp(c.getInt("url.timeout-seconds", 15), 1, 120),
                clamp(c.getInt("url.max-redirects", 3), 0, 10),
                Math.max(250, c.getLong("network.handshake-timeout-ms", 3000)),
                clamp(c.getInt("network.send-rate-kib", 512), 16, 1_000_000),
                Math.max(16, c.getDouble("network.view-distance", 96)),
                Math.max(0.5, c.getDouble("placement.default-width", 3)),
                fit,
                Math.max(4, c.getDouble("placement.reach", 32)),
                clamp(c.getInt("uploads.per-minute", 3), 1, 1000),
                c.getBoolean("web.enabled", false),
                c.getString("web.bind", "0.0.0.0"),
                clamp(c.getInt("web.port", 8765), 1, 65535),
                publicUrl,
                clamp(c.getInt("web.token-minutes", 10), 1, 1440),
                c.getBoolean("web.serve-media", false),
                c.getBoolean("fallback.enabled", true),
                c.getBoolean("fallback.dithering", true),
                clamp(c.getInt("fallback.gif-max-frames", 60), 1, 500),
                Map.copyOf(limits));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
