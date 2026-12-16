package us.iorilabs.bukkit.profile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import us.iorilabs.api.player.PlayerStats;
import us.iorilabs.api.storage.SqlStorage;
import us.iorilabs.bukkit.IoriCorePlugin;

public final class PlayerStatsService implements Listener {

    private static final long REFRESH_TICKS = 20L * 60L;
    private static final long MILLIS_PER_TICK = 50L;
    private static final Statistic PLAY_TICKS = playTicks();

    private final IoriCorePlugin plugin;
    private final SqlStorage storage;
    private final Map<UUID, PlayerStats> cache = new ConcurrentHashMap<>();
    private volatile boolean networkTables = true;
    private BukkitTask task;

    public PlayerStatsService(IoriCorePlugin plugin, SqlStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, REFRESH_TICKS);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        cache.clear();
    }

    public PlayerStats get(UUID playerId) {
        return playerId == null ? PlayerStats.EMPTY : cache.getOrDefault(playerId, PlayerStats.EMPTY);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        cache.remove(event.getPlayer().getUniqueId());
    }

    private void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) refresh(player);
    }

    private void refresh(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerStats previous = get(uuid);
        PlayerStats local = previous
            .toBuilder()
            .kills(player.getStatistic(Statistic.PLAYER_KILLS))
            .deaths(player.getStatistic(Statistic.DEATHS))
            .playtimeMillis(
                previous.playtimeMillis() > 0L
                    ? previous.playtimeMillis()
                    : player.getStatistic(PLAY_TICKS) * MILLIS_PER_TICK
            )
            .firstJoin(previous.firstJoin() > 0L ? previous.firstJoin() : player.getFirstPlayed())
            .lastJoin(previous.lastJoin() > 0L ? previous.lastJoin() : System.currentTimeMillis())
            .build();
        cache.put(uuid, local);

        if (!networkTables || storage == null || !storage.isConnected()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerStats network = loadNetwork(uuid, local);
            cache.computeIfPresent(uuid, (id, current) -> network);
        });
    }

    private PlayerStats loadNetwork(UUID uuid, PlayerStats local) {
        PlayerStats.PlayerStatsBuilder builder = local.toBuilder();
        try (Connection connection = storage.connection()) {
            try (
                PreparedStatement ps = connection.prepareStatement(
                    "SELECT first_join, last_join FROM ip_players WHERE uuid = ?"
                )
            ) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) builder.firstJoin(rs.getLong(1)).lastJoin(rs.getLong(2));
                }
            }
            try (
                PreparedStatement ps = connection.prepareStatement(
                    "SELECT millis FROM ip_playtime WHERE uuid = ? AND scope = 'total'"
                )
            ) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) builder.playtimeMillis(rs.getLong(1));
                }
            }
            try (
                PreparedStatement ps = connection.prepareStatement(
                    "SELECT COUNT(*) FROM ip_friends WHERE uuid_a = ? OR uuid_b = ?"
                )
            ) {
                ps.setString(1, uuid.toString());
                ps.setString(2, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) builder.friends(rs.getInt(1));
                }
            }
        } catch (SQLException ex) {
            if (missingTable(ex)) {
                networkTables = false;
                plugin.getLogger().info("Proxy tables not found in this database · player stats are local only");
            } else {
                plugin.getLogger().fine("Player stats load failed: " + ex.getMessage());
            }
        }
        return builder.build();
    }

    private static boolean missingTable(SQLException ex) {
        return ex.getSQLState() != null && ex.getSQLState().startsWith("42S0");
    }

    private static Statistic playTicks() {
        try {
            return Statistic.valueOf("PLAY_ONE_MINUTE");
        } catch (IllegalArgumentException ex) {
            return Statistic.valueOf("PLAY_ONE_TICK");
        }
    }
}
