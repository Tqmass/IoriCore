package us.iorilabs.bukkit.discord;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.api.redis.NetworkEventType;
import us.iorilabs.api.redis.RedisSigner;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.redis.CoreRedisEvent;
import us.iorilabs.bukkit.redis.CoreRedisService;

public final class RemoteCommandService {

    private static final int MAX_LENGTH = 200;

    private final IoriCorePlugin plugin;
    private volatile boolean enabled;
    private volatile Set<String> allowed = Set.of();

    public RemoteCommandService(IoriCorePlugin plugin, DiscordConfig config) {
        this.plugin = plugin;
        reload(config);

        CoreRedisService redis = plugin.redis();
        if (redis != null) redis.subscribe(NetworkEventType.COMMAND_EXECUTE, this::onCommand);
    }

    public void reload(DiscordConfig config) {
        this.enabled = config != null && config.remoteCommandsEnabled();
        this.allowed = config == null ? Set.of() : config.remoteCommandsAllowed();
    }

    public void stop() {
        enabled = false;
    }

    private void onCommand(CoreRedisEvent event) {
        if (!enabled || event == null || event.data() == null) return;

        JsonObject data = event.data();
        String server = read(data, NetworkEventKeys.SERVER);
        if (!server.equalsIgnoreCase(plugin.settings().getString("SETTINGS.SERVER-NAME", "").trim())) return;

        String command = read(data, NetworkEventKeys.COMMAND);
        String actor = read(data, NetworkEventKeys.ACTOR);
        if (!permitted(command)) {
            plugin.getLogger().warning("Remote command rejected from " + actor + ": " + printable(command));
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.getLogger().info("Remote command from Discord (" + actor + "): " + command);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        });
    }

    private boolean permitted(String command) {
        CoreRedisService redis = plugin.redis();
        if (redis == null || !RedisSigner.enabled(redis.settings().secret())) return false;
        if (command.isEmpty() || command.length() > MAX_LENGTH) return false;
        if (command.chars().anyMatch(Character::isISOControl)) return false;
        return allowed.contains(command.split("\\s+", 2)[0].toLowerCase(Locale.ROOT));
    }

    private static String read(JsonObject data, String key) {
        return data.has(key) && !data.get(key).isJsonNull() ? data.get(key).getAsString().trim() : "";
    }

    private static String printable(String value) {
        String clean = value.replaceAll("\\p{Cntrl}", "");
        return clean.length() > MAX_LENGTH ? clean.substring(0, MAX_LENGTH) : clean;
    }
}
