package us.iorilabs.bukkit.modules.staffauth.command;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import us.iorilabs.api.redis.NetworkEventType;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.redis.CoreRedisEvent;
import us.iorilabs.bukkit.redis.CoreRedisService;

// ~ Las cuentas de staff viven en el proxy: la consola del servidor solo le pasa el comando por Redis.
public final class ProxyStaffRegBridge {

    private static final Set<String> ACTIONS = Set.of("create", "reset", "lock", "unlock", "remove", "info");
    private static final long TIMEOUT_TICKS = 60L;

    private final IoriCorePlugin plugin;
    private final Set<String> waiting = ConcurrentHashMap.newKeySet();

    public ProxyStaffRegBridge(IoriCorePlugin plugin) {
        this.plugin = plugin;
        CoreRedisService redis = plugin.redis();
        if (redis != null) redis.subscribe(NetworkEventType.STAFFREG_CONSOLE_REPLY, this::onReply);
    }

    public boolean handles(String[] args) {
        CoreRedisService redis = plugin.redis();
        return (
            redis != null && redis.enabled() && args.length > 0 && ACTIONS.contains(args[0].toLowerCase(Locale.ROOT))
        );
    }

    public void forward(String[] args) {
        String request = UUID.randomUUID().toString();
        waiting.add(request);
        JsonObject data = new JsonObject();
        data.addProperty("request", request);
        data.addProperty("args", String.join(" ", args));
        plugin.redis().publish(NetworkEventType.STAFFREG_CONSOLE, data);
        Bukkit.getScheduler().runTaskLater(
            plugin,
            () -> {
                if (waiting.remove(request)) print(plugin.language().plain("STAFFREG.PROXY-NO-REPLY"));
            },
            TIMEOUT_TICKS
        );
    }

    private void onReply(CoreRedisEvent event) {
        JsonObject data = event == null ? null : event.data();
        if (data == null || !data.has("request") || !data.has("lines")) return;
        if (!waiting.remove(data.get("request").getAsString())) return;
        print(data.get("lines").getAsString());
    }

    private void print(String lines) {
        for (String line : lines.split("\n")) {
            if (!line.trim().isEmpty()) Bukkit.getConsoleSender().sendMessage(line);
        }
    }
}
