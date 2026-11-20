package dev.xcrafttm.xcframe.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Client options, stored as {@code config/xcframe.json}. */
public final class ClientConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Frames farther away than this (blocks) are not drawn. */
    public int renderDistance = 96;
    /** Disk cache size limit in MiB; least recently used files are deleted first. */
    public int cacheSizeMb = 1024;
    /** Draw every frame full-bright, ignoring world light and the frame's own setting. */
    public boolean fullBright = false;
    /** GPU memory for frame textures in MiB; the least recently seen media is unloaded first. */
    public int textureMemoryMb = 768;
    /** Largest texture side the mod accepts from the server. */
    public int maxTextureSize = 4096;
    /** Largest frame count the mod accepts for one GIF. */
    public int maxGifFrames = 500;
    /** Master switch: draw frames at all. */
    public boolean showFrames = true;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("xcframe.json");
    }

    public static ClientConfig load() {
        Path file = file();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                ClientConfig config = GSON.fromJson(reader, ClientConfig.class);
                if (config != null) {
                    config.clamp();
                    return config;
                }
            } catch (IOException | RuntimeException e) {
                XCFrameClient.LOGGER.warn("Could not read {}, using defaults: {}", file, e.getMessage());
            }
        }
        ClientConfig config = new ClientConfig();
        config.save();
        return config;
    }

    public void clamp() {
        renderDistance = Math.clamp(renderDistance, 16, 512);
        cacheSizeMb = Math.clamp(cacheSizeMb, 64, 65536);
        textureMemoryMb = Math.clamp(textureMemoryMb, 64, 16384);
        maxTextureSize = Math.clamp(maxTextureSize, 256, 16384);
        maxGifFrames = Math.clamp(maxGifFrames, 1, 5000);
    }

    public void save() {
        clamp();
        try {
            Files.createDirectories(file().getParent());
            try (Writer writer = Files.newBufferedWriter(file())) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            XCFrameClient.LOGGER.warn("Could not save {}: {}", file(), e.getMessage());
        }
    }
}
