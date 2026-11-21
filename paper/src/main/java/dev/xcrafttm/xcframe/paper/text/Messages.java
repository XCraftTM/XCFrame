package dev.xcrafttm.xcframe.paper.text;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Chat texts from {@code messages_<language>.yml} (MiniMessage). Missing keys fall back to the bundled English file,
 * so a text never shows up as a raw key or placeholder.
 */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final YamlConfiguration texts;
    private final YamlConfiguration fallback;
    private final TagResolver prefix;

    private Messages(YamlConfiguration texts, YamlConfiguration fallback) {
        this.texts = texts;
        this.fallback = fallback;
        this.prefix = Placeholder.parsed("prefix", raw("prefix"));
    }

    public static Messages load(JavaPlugin plugin, String language, Logger logger) {
        for (String lang : List.of("en", "de")) {
            File file = new File(plugin.getDataFolder(), "messages_" + lang + ".yml");
            if (!file.exists()) {
                plugin.saveResource("messages_" + lang + ".yml", false);
            }
        }
        YamlConfiguration fallback = bundled(plugin, "messages_en.yml");
        File file = new File(plugin.getDataFolder(), "messages_" + language + ".yml");
        if (!file.exists()) {
            logger.warning("messages_" + language + ".yml not found, using English");
            file = new File(plugin.getDataFolder(), "messages_en.yml");
        }
        YamlConfiguration texts = YamlConfiguration.loadConfiguration(file);
        YamlConfiguration bundledSame = bundled(plugin, file.getName());
        texts.setDefaults(bundledSame != null ? bundledSame : fallback);
        return new Messages(texts, fallback);
    }

    private static YamlConfiguration bundled(JavaPlugin plugin, String name) {
        InputStream in = plugin.getResource(name);
        if (in == null) {
            return null;
        }
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private String raw(String key) {
        String value = texts.isString(key) ? texts.getString(key) : null;
        if (value == null && fallback != null && fallback.isString(key)) {
            value = fallback.getString(key);
        }
        return value != null ? value : "<#ff7a7a>" + key;
    }

    public Component component(String key, TagResolver... resolvers) {
        return MM.deserialize(raw(key), TagResolver.resolver(prefix, TagResolver.resolver(resolvers)));
    }

    public void send(CommandSender to, String key, TagResolver... resolvers) {
        to.sendMessage(component(key, resolvers));
    }

    /** Plain text for packets shown by the mod (it renders its own colours). The chat prefix is left out. */
    public String plain(String key, TagResolver... resolvers) {
        Component component = MM.deserialize(raw(key),
                TagResolver.resolver(Placeholder.unparsed("prefix", ""), TagResolver.resolver(resolvers)));
        return PlainTextComponentSerializer.plainText().serialize(component).strip();
    }

    /** Unformatted placeholder: the value is shown as-is, never parsed as MiniMessage. */
    public static TagResolver arg(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public static TagResolver comp(String name, Component value) {
        return Placeholder.component(name, value);
    }
}
