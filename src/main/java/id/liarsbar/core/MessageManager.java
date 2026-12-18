package id.liarsbar.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class MessageManager {

    private final LiarsBarPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private FileConfiguration messagesConfig;
    private String rawPrefix = "";

    public MessageManager(LiarsBarPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public final void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.messagesConfig = YamlConfiguration.loadConfiguration(file);
        InputStream defaultStream = plugin.getResource("messages.yml");
        if (defaultStream != null) {
            YamlConfiguration defaultCfg = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defaultStream, StandardCharsets.UTF_8)
            );
            this.messagesConfig.setDefaults(defaultCfg);
        }
        this.rawPrefix = this.messagesConfig.getString("prefix",
                "<dark_gray>[<gold><bold>Liar's Bar</bold></gold><dark_gray>] <reset>");
    }

    public String escapePlayerInput(String rawInput) {
        if (rawInput == null) return "";
        return miniMessage.escapeTags(rawInput);
    }

    public String formatRawString(String path, String... placeholders) {
        String template = messagesConfig.getString(path, "<red>Missing message: " + path);
        return applyPlaceholders(template, placeholders);
    }

    public Component getRaw(String path, String... placeholders) {
        return miniMessage.deserialize(formatRawString(path, placeholders));
    }

    public Component getWithPrefix(String path, String... placeholders) {
        return miniMessage.deserialize(rawPrefix + formatRawString(path, placeholders));
    }

    public Component parse(String miniMessageText, String... placeholders) {
        return miniMessage.deserialize(applyPlaceholders(miniMessageText, placeholders));
    }

    public void send(CommandSender target, String path, String... placeholders) {
        if (target == null) return;
        target.sendMessage(getWithPrefix(path, placeholders));
    }

    public void sendRaw(CommandSender target, String path, String... placeholders) {
        if (target == null) return;
        target.sendMessage(getRaw(path, placeholders));
    }

    private String applyPlaceholders(String text, String... placeholders) {
        if (text == null || placeholders == null || placeholders.length < 2) {
            return text == null ? "" : text;
        }
        String result = text;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String key = placeholders[i];
            String value = placeholders[i + 1] == null ? "" : placeholders[i + 1];
            if (!key.startsWith("<")) key = "<" + key + ">";
            result = result.replace(key, value);
        }
        return result;
    }

    public MiniMessage getMiniMessage() { return miniMessage; }
}
