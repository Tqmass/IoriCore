package us.iorilabs.bukkit.modules.accountbrand;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
public final class ClientBrandService implements PluginMessageListener {

    private static final String[] CHANNELS = { "MC|Brand", "minecraft:brand" };
    private static final int MAX_LENGTH = 24;
    private static final String[][] KNOWN = {
        { "lunarclient", "Lunar Client" },
        { "badlion", "Badlion Client" },
        { "feather", "Feather Client" },
        { "labymod", "LabyMod" },
        { "neoforge", "NeoForge" },
        { "fml", "Forge" },
        { "forge", "Forge" },
        { "fabric", "Fabric" },
        { "quilt", "Quilt" },
        { "liteloader", "LiteLoader" },
        { "optifine", "OptiFine" },
        { "geyser", "Geyser" },
        { "vanilla", "Vanilla" },
    };

    private final IoriCorePlugin plugin;
    private final Map<UUID, String> brands = new ConcurrentHashMap<>();

    // ~ Cada versión del servidor acepta solo uno de los dos nombres de canal; el otro lanza y se ignora.
    void register() {
        for (String channel : CHANNELS) {
            try {
                Bukkit.getMessenger().registerIncomingPluginChannel(plugin, channel, this);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    void unregister() {
        for (String channel : CHANNELS) {
            try {
                Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, channel, this);
            } catch (IllegalArgumentException ignored) {}
        }
        brands.clear();
    }

    void forget(UUID id) {
        brands.remove(id);
    }

    boolean known(Player player) {
        return brands.containsKey(player.getUniqueId());
    }

    // ~ Nombre legible del cliente, o null si todavía no lo ha dicho.
    String display(Player player) {
        String raw = brands.get(player.getUniqueId());
        if (raw == null || raw.isEmpty()) return null;

        String lower = raw.toLowerCase(Locale.ROOT);
        for (String[] known : KNOWN) {
            if (lower.contains(known[0])) return known[1];
        }
        return raw;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        String brand = clean(read(data));
        if (!brand.isEmpty()) brands.put(player.getUniqueId(), brand);
    }

    private static String read(byte[] data) {
        if (data == null || data.length == 0) return "";
        int length = 0;
        int shift = 0;
        int index = 0;
        while (index < data.length && index < 5) {
            byte current = data[index++];
            length |= (current & 0x7F) << shift;
            shift += 7;
            if ((current & 0x80) == 0) break;
        }
        boolean prefixed = length == data.length - index;
        return prefixed
            ? new String(data, index, length, StandardCharsets.UTF_8)
            : new String(data, StandardCharsets.UTF_8);
    }

    // ~ El cliente escribe lo que quiere: fuera colores y símbolos, y nunca más de MAX_LENGTH letras.
    private static String clean(String raw) {
        StringBuilder out = new StringBuilder();
        for (char symbol : raw.toCharArray()) {
            if (symbol == '§' || symbol == '&' || symbol < ' ' || symbol > '~') continue;
            out.append(symbol);
            if (out.length() >= MAX_LENGTH) break;
        }
        return out.toString().trim();
    }
}
