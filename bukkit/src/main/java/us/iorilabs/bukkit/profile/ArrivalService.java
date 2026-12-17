package us.iorilabs.bukkit.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
public final class ArrivalService implements Listener {

    private static final long PROXY_WAIT_TICKS = 40L;

    private final IoriCorePlugin plugin;
    private final Map<UUID, PlayerProfilePayload> profiles = new ConcurrentHashMap<>();
    private final List<BiConsumer<Player, PlayerProfilePayload>> handlers = new ArrayList<>();
    private int localPlayers;

    public void start() {
        localPlayers = Bukkit.getOfflinePlayers().length;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        handlers.clear();
        profiles.clear();
    }

    public void subscribe(BiConsumer<Player, PlayerProfilePayload> handler) {
        handlers.add(handler);
    }

    public void unsubscribe(BiConsumer<Player, PlayerProfilePayload> handler) {
        handlers.remove(handler);
    }

    public PlayerProfilePayload get(UUID playerId) {
        return playerId == null ? null : profiles.get(playerId);
    }

    public static boolean firstJoin(PlayerProfilePayload profile) {
        return profile != null && profile.joins() == 1;
    }

    public static String countryName(PlayerProfilePayload profile, String language) {
        if (profile == null || profile.country().isEmpty()) return "?";
        String name = new Locale("", profile.country()).getDisplayCountry(new Locale(language));
        return name.isEmpty() ? profile.country() : name;
    }

    public void accept(Player player, PlayerProfilePayload profile) {
        PlayerProfilePayload complete = profile.joins() > 0 ? profile : withLocalCounters(player, profile);
        PlayerProfilePayload previous = profiles.put(player.getUniqueId(), complete);
        if (previous == null) new ArrayList<>(handlers).forEach(handler -> handler.accept(player, complete));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        profiles.remove(player.getUniqueId());
        if (!player.hasPlayedBefore()) localPlayers++;
        Bukkit.getScheduler().runTaskLater(
            plugin,
            () -> {
                if (!player.isOnline() || profiles.containsKey(player.getUniqueId())) return;
                accept(player, new PlayerProfilePayload(true, "", "", "", 0, 0));
            },
            PROXY_WAIT_TICKS
        );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        profiles.remove(event.getPlayer().getUniqueId());
    }

    private PlayerProfilePayload withLocalCounters(Player player, PlayerProfilePayload profile) {
        boolean first = !player.hasPlayedBefore();
        return new PlayerProfilePayload(
            profile.networkJoin(),
            profile.account(),
            profile.device(),
            profile.country(),
            first ? 1 : Math.max(2, player.getStatistic(Statistic.LEAVE_GAME) + 1),
            first ? localPlayers : 0
        );
    }
}
