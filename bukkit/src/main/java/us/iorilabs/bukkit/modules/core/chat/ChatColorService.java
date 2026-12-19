package us.iorilabs.bukkit.modules.core.chat;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.storage.StoragePaths;

public final class ChatColorService {

    public static final String PERMISSION = "ioricore.chatcolor";

    private final IoriCorePlugin plugin;
    private final File file;
    private final Map<UUID, ChatColor> chosen = new ConcurrentHashMap<>();

    public ChatColorService(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.file = StoragePaths.server(plugin, "chat-colors.yml");
        load();
    }

    public static List<ChatColor> colors() {
        List<ChatColor> colors = new ArrayList<>();
        for (ChatColor color : ChatColor.values()) {
            if (color.isColor()) colors.add(color);
        }
        return colors;
    }

    public static String label(ChatColor color) {
        return color.name().toLowerCase(Locale.ROOT);
    }

    public static ChatColor parse(String input) {
        String wanted = plain(input);
        for (ChatColor color : colors()) {
            if (plain(color.name()).equals(wanted)) return color;
        }
        return null;
    }

    private static String plain(String name) {
        return name.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
    }

    public String prefixFor(Player player) {
        ChatColor color = current(player);
        return color == null ? "" : color.toString();
    }

    // ~ El permiso se comprueba en cada mensaje: si se lo quitan, el color deja de aplicarse sin tocar el archivo.
    public ChatColor current(Player player) {
        ChatColor color = chosen.get(player.getUniqueId());
        return color != null && allowed(player, color) ? color : null;
    }

    public boolean allowed(Player player, ChatColor color) {
        return (
            player.hasPermission(PERMISSION + "." + label(color)) ||
            player.hasPermission(PERMISSION + ".*") ||
            player.hasPermission("ioricore.admin")
        );
    }

    public List<ChatColor> available(Player player) {
        List<ChatColor> available = new ArrayList<>();
        for (ChatColor color : colors()) {
            if (allowed(player, color)) available.add(color);
        }
        return available;
    }

    public void set(UUID id, ChatColor color) {
        chosen.put(id, color);
        save();
    }

    public void clear(UUID id) {
        if (chosen.remove(id) != null) save();
    }

    private void load() {
        if (!file.exists()) return;
        FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            ChatColor color = parse(yaml.getString(key, ""));
            if (color == null) continue;
            try {
                chosen.put(UUID.fromString(key), color);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    private void save() {
        FileConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, ChatColor> entry : chosen.entrySet()) {
            yaml.set(entry.getKey().toString(), entry.getValue().name());
        }
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed to save chat colours", ex);
        }
    }
}
