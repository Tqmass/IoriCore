package us.iorilabs.proxy.ranks;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.database.mysql.MySqlStorageService;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;

// ~ Lleva al proxy los rangos dados con /grant: permisos y prefijo. LuckPerms, si responde, manda.
@RequiredArgsConstructor
public final class NetworkRankService {

    private static final long REFRESH_MILLIS = 60_000L;

    private final ProxyPlatform platform;
    private final StorageService storage;
    private final ProxyLogger logger;
    private final Map<UUID, Entry> cache = new ConcurrentHashMap<>();

    public void load(UUID playerId) {
        if (playerId == null || !storage.isConnected()) return;
        Optional<MySqlStorageService> mysql = storage.mysql();
        if (mysql.isEmpty()) return;

        try (Connection connection = mysql.get().connection()) {
            cache.put(playerId, read(connection, playerId));
        } catch (SQLException ex) {
            logger.warn("Network ranks unavailable: " + ex.getMessage());
        }
    }

    public void refresh(UUID playerId) {
        if (playerId != null && cache.containsKey(playerId)) platform.asyncExecutor().execute(() -> load(playerId));
    }

    public void refreshAll() {
        cache.keySet().forEach(this::refresh);
    }

    public void forget(UUID playerId) {
        if (playerId != null) cache.remove(playerId);
    }

    public Optional<Boolean> permission(UUID playerId, String node) {
        Entry entry = current(playerId);
        if (entry == null || node == null || node.isBlank()) return Optional.empty();
        return Optional.ofNullable(entry.find(node.toLowerCase(Locale.ROOT)));
    }

    public String prefix(UUID playerId) {
        Entry entry = current(playerId);
        return entry == null ? "" : entry.prefix;
    }

    private Entry current(UUID playerId) {
        Entry entry = playerId == null ? null : cache.get(playerId);
        if (entry == null) return null;

        long now = System.currentTimeMillis();
        if (now - entry.loadedAt > REFRESH_MILLIS && entry.refreshing.compareAndSet(false, true)) refresh(playerId);
        return entry.expiresAt > 0L && entry.expiresAt <= now ? null : entry;
    }

    private static Entry read(Connection connection, UUID playerId) throws SQLException {
        long now = System.currentTimeMillis();
        Map<String, RankRow> ranks = ranks(connection);
        List<RankRow> held = new ArrayList<>();
        long expiresAt = 0L;
        try (
            PreparedStatement ps = connection.prepareStatement(
                "SELECT r.rank_key, g.expires_at FROM ic_grants g JOIN ic_ranks r ON r.id = g.rank_id " +
                    "WHERE g.player_uuid = ? AND g.removed_at IS NULL AND g.scope = 'GLOBAL' " +
                    "AND (g.expires_at IS NULL OR g.expires_at > ?)"
            )
        ) {
            ps.setString(1, playerId.toString());
            ps.setLong(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    RankRow rank = ranks.get(key(rs.getString(1)));
                    if (rank != null) held.add(rank);
                    long expires = rs.getLong(2);
                    if (expires > 0L) expiresAt = expiresAt == 0L ? expires : Math.min(expiresAt, expires);
                }
            }
        }
        if (held.isEmpty()) ranks.values().stream().filter(RankRow::base).findFirst().ifPresent(held::add);

        Map<String, Boolean> nodes = new HashMap<>();
        RankRow top = null;
        boolean admin = false;
        for (RankRow rank : held) {
            if (top == null || rank.weight > top.weight) top = rank;
            admin |= rank.admin;
            for (RankRow inherited : lineage(rank, ranks)) inherited.nodes.forEach(node -> merge(nodes, node));
        }
        if (!admin) nodes.remove("*");
        return new Entry(nodes, top == null ? "" : top.prefix, now, expiresAt, new AtomicBoolean());
    }

    private static Map<String, RankRow> ranks(Connection connection) throws SQLException {
        Map<String, RankRow> byKey = new HashMap<>();
        Map<String, RankRow> byId = new HashMap<>();
        try (
            PreparedStatement ps = connection.prepareStatement(
                "SELECT id, rank_key, prefix, priority, admin, default_rank, parents FROM ic_ranks WHERE scope = 'GLOBAL'"
            );
            ResultSet rs = ps.executeQuery()
        ) {
            while (rs.next()) {
                String parents = rs.getString(7);
                RankRow rank = new RankRow(
                    rs.getString(3) == null ? "" : rs.getString(3),
                    rs.getInt(4),
                    rs.getBoolean(5),
                    rs.getBoolean(6),
                    parents == null || parents.isBlank() ? List.of() : List.of(parents.split(",")),
                    new ArrayList<>()
                );
                byId.put(rs.getString(1), rank);
                byKey.put(key(rs.getString(2)), rank);
            }
        }
        try (
            PreparedStatement ps = connection.prepareStatement("SELECT rank_id, permission FROM ic_rank_permissions");
            ResultSet rs = ps.executeQuery()
        ) {
            while (rs.next()) {
                RankRow rank = byId.get(rs.getString(1));
                if (rank != null && rs.getString(2) != null) rank.nodes.add(rs.getString(2));
            }
        }
        return byKey;
    }

    private static List<RankRow> lineage(RankRow rank, Map<String, RankRow> ranks) {
        List<RankRow> out = new ArrayList<>();
        Set<RankRow> visited = new HashSet<>();
        Deque<RankRow> pending = new ArrayDeque<>(List.of(rank));
        while (!pending.isEmpty()) {
            RankRow current = pending.poll();
            if (!visited.add(current)) continue;
            out.add(current);
            for (String parent : current.parents) {
                RankRow found = ranks.get(key(parent));
                if (found != null) pending.add(found);
            }
        }
        return out;
    }

    // ~ "-nodo" niega y una negación siempre gana. "nodo@servidor" solo vale en ese servidor, no en el proxy.
    private static void merge(Map<String, Boolean> nodes, String raw) {
        String node = raw.trim().toLowerCase(Locale.ROOT);
        boolean value = !node.startsWith("-");
        if (!value) node = node.substring(1);
        if (node.isEmpty() || node.indexOf('@') >= 0) return;
        nodes.merge(node, value, (current, next) -> current && next);
    }

    private static String key(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private record RankRow(
        String prefix,
        int weight,
        boolean admin,
        boolean base,
        List<String> parents,
        List<String> nodes
    ) {}

    private record Entry(
        Map<String, Boolean> nodes,
        String prefix,
        long loadedAt,
        long expiresAt,
        AtomicBoolean refreshing
    ) {
        Boolean find(String node) {
            Boolean exact = nodes.get(node);
            if (exact != null) return exact;
            for (int dot = node.lastIndexOf('.'); dot > 0; dot = node.lastIndexOf('.', dot - 1)) {
                Boolean wildcard = nodes.get(node.substring(0, dot) + ".*");
                if (wildcard != null) return wildcard;
            }
            return nodes.get("*");
        }
    }
}
