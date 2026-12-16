package us.iorilabs.bukkit.hook;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.util.BoardPlaceholders;
import us.iorilabs.bukkit.util.ColorUtil;

@RequiredArgsConstructor
public final class IoriCoreExpansion extends PlaceholderExpansion {

    private static final long CACHE_MILLIS = 1_000L;
    private static final int MAX_CACHED = 512;

    private final IoriCorePlugin plugin;
    private final Map<UUID, Snapshot> cache = new ConcurrentHashMap<>();

    @Override
    public String getIdentifier() {
        return "ioricore";
    }

    @Override
    public String getAuthor() {
        return "IoriLabs";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null || params == null) return "";

        long now = System.currentTimeMillis();
        Snapshot snapshot = cache.get(player.getUniqueId());
        if (snapshot == null || now - snapshot.createdAt() >= CACHE_MILLIS) {
            if (cache.size() >= MAX_CACHED) cache.values().removeIf(old -> now - old.createdAt() >= CACHE_MILLIS);
            snapshot = new Snapshot(now, BoardPlaceholders.of(plugin, player));
            cache.put(player.getUniqueId(), snapshot);
        }
        String value = snapshot.values().get(params.toLowerCase(Locale.ROOT));
        return value == null ? null : ColorUtil.translate(value);
    }

    private record Snapshot(long createdAt, Map<String, String> values) {}
}
