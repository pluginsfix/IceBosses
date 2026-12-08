package pluginsfix.icebosses.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MessageService {
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer LEGACY_SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private YamlConfiguration messages;
    private String prefix;

    public MessageService(YamlConfiguration messages) {
        reload(messages);
    }

    public void reload(YamlConfiguration messages) {
        this.messages = messages;
        this.prefix = messages.getString("prefix");
    }

    public String getRaw(String key) {
        return messages.getString(key);
    }

    public List<String> getRawList(String key) {
        return messages.getStringList(key);
    }

    public Component parse(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        String resolved = prefix != null ? text.replace("{prefix}", prefix) : text;
        Matcher matcher = HEX_PATTERN.matcher(resolved);
        StringBuilder buffer = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            matcher.appendReplacement(buffer, "&#" + hex);
        }
        matcher.appendTail(buffer);
        return LEGACY_SERIALIZER.deserialize(buffer.toString())
                .decoration(TextDecoration.ITALIC, false);
    }

    public Component format(String key, Map<String, String> placeholders) {
        String raw = getRaw(key);
        if (raw == null) {
            return Component.text(key);
        }
        String formatted = applyPlaceholders(raw, placeholders);
        return parse(formatted);
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Map.of());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        sender.sendMessage(format(key, placeholders));
    }

    public void sendList(CommandSender sender, String key) {
        for (String line : getRawList(key)) {
            sender.sendMessage(parse(line));
        }
    }

    public void broadcast(String key, Map<String, String> placeholders) {
        Component component = format(key, placeholders);
        Bukkit.getServer().sendMessage(component);
    }

    public void broadcastNearby(org.bukkit.Location center, double radius, String key, Map<String, String> placeholders) {
        Component component = format(key, placeholders);
        double radiusSquared = radius * radius;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld().equals(center.getWorld()) && player.getLocation().distanceSquared(center) <= radiusSquared) {
                player.sendMessage(component);
            }
        }
    }

    private String applyPlaceholders(String input, Map<String, String> placeholders) {
        String result = input;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }
}
