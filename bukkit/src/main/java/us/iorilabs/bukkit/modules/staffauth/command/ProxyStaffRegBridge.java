package us.iorilabs.bukkit.modules.staffauth.command;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import us.iorilabs.api.redis.NetworkEventType;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.redis.CoreRedisEvent;
import us.iorilabs.bukkit.redis.CoreRedisService;

// ~ Las cuentas de staff viven en el proxy: la consola del servidor solo le pasa el comando por Redis.
public final class ProxyStaffRegBridge {

    private static final Set<String> ACTIONS = Set.of("create", "reset", "lock", "unlock", "remove", "info");
    private static final long TIMEOUT_TICKS = 60L;

    private final IoriCorePlugin plugin;
    private final Map<String, CommandSender> waiting = new ConcurrentHashMap<>();

    public ProxyStaffRegBridge(IoriCorePlugin plugin) {
        this.plugin = plugin;
        CoreRedisService redis = plugin.redis();
        if (redis != null) redis.subscribe(NetworkEventType.STAFFREG_CONSOLE_REPLY, this::onReply);
    }

    public boolean handles(String[] args) {
        CoreRedisService redis = plugin.redis();
        return (
            redis != null && redis.enabled() && (args.length == 0 || ACTIONS.contains(args[0].toLowerCase(Locale.ROOT)))
        );
    }

    public void forward(CommandSender sender, String[] args) {
        String request = UUID.randomUUID().toString();
        waiting.put(request, sender);
        JsonObject data = new JsonObject();
        data.addProperty("request", request);
        data.addProperty("args", String.join(" ", args));
        plugin.redis().publish(NetworkEventType.STAFFREG_CONSOLE, data);
        Bukkit.getScheduler().runTaskLater(
            plugin,
            () -> {
                CommandSender late = waiting.remove(request);
                if (late != null) late.sendMessage(plugin.language().raw(late, "STAFFREG.PROXY-NO-REPLY"));
            },
            TIMEOUT_TICKS
        );
    }

    private void onReply(CoreRedisEvent event) {
        JsonObject data = event == null ? null : event.data();
        if (data == null || !data.has("request") || !data.has("lines")) return;
        CommandSender sender = waiting.remove(data.get("request").getAsString());
        if (sender == null) return;
        String lines = data.get("lines").getAsString();
        Bukkit.getScheduler().runTask(plugin, () -> print(sender, lines));
    }

    private void print(CommandSender sender, String lines) {
        for (String line : lines.split("\n")) {
            if (!line.trim().isEmpty()) sender.sendMessage(line);
        }
    }
}
