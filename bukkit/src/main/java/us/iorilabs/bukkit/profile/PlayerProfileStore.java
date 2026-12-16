package us.iorilabs.bukkit.profile;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import us.iorilabs.api.storage.SqlStorage;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
public final class PlayerProfileStore {

    private static final long UNLOAD_DELAY_TICKS = 100L;

    private final IoriCorePlugin plugin;
    private final SqlStorage storage;
    private final Map<UUID, Map<String, String>> cache = new ConcurrentHashMap<>();

    public boolean active() {
        return storage != null && storage.isConnected();
    }

    public void preload(UUID uuid) {
        if (uuid == null || !active()) return;
        cache.put(uuid, load(uuid));
    }

    public String get(UUID uuid, String key) {
        if (uuid == null || key == null || !active()) return null;
        return fields(uuid).get(key);
    }

    public boolean hasAny(UUID uuid, String prefix) {
        if (uuid == null || prefix == null || !active()) return false;
        for (String key : fields(uuid).keySet()) {
            if (key.startsWith(prefix)) return true;
        }
        return false;
    }

    public void set(UUID uuid, String key, String value) {
        if (key == null) return;
        Map<String, String> single = new HashMap<>();
        single.put(key, value);
        setAll(uuid, single);
    }

    public void setAll(UUID uuid, Map<String, String> values) {
        if (uuid == null || values == null || values.isEmpty() || !active()) return;

        Map<String, String> fields = fields(uuid);
        Map<String, String> changed = new HashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String value = entry.getValue() == null || entry.getValue().isEmpty() ? null : entry.getValue();
            if (Objects.equals(fields.get(entry.getKey()), value)) continue;

            if (value == null) fields.remove(entry.getKey());
            else fields.put(entry.getKey(), value);
            changed.put(entry.getKey(), value);
        }
        if (changed.isEmpty()) return;

        if (!plugin.isEnabled()) {
            write(uuid, changed);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(uuid, changed));
    }

    public void unloadLater(UUID uuid) {
        if (uuid == null || !plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(
            plugin,
            () -> {
                if (Bukkit.getPlayer(uuid) == null) cache.remove(uuid);
            },
            UNLOAD_DELAY_TICKS
        );
    }

    private Map<String, String> fields(UUID uuid) {
        return cache.computeIfAbsent(uuid, this::load);
    }

    private Map<String, String> load(UUID uuid) {
        Map<String, String> fields = new ConcurrentHashMap<>();
        try (
            Connection connection = storage.connection();
            PreparedStatement ps = connection.prepareStatement(
                "SELECT field, field_value FROM ic_player_profile WHERE player_uuid = ?"
            )
        ) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String value = rs.getString(2);
                    if (value != null && !value.isEmpty()) fields.put(rs.getString(1), value);
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Profile load failed · " + uuid, ex);
        }
        return fields;
    }

    private void write(UUID uuid, Map<String, String> changed) {
        try (Connection connection = storage.connection()) {
            try (
                PreparedStatement upsert = connection.prepareStatement(
                    "INSERT INTO ic_player_profile (player_uuid, field, field_value, updated_at) VALUES (?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE field_value = VALUES(field_value), updated_at = VALUES(updated_at)"
                );
                PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM ic_player_profile WHERE player_uuid = ? AND field = ?"
                )
            ) {
                long now = System.currentTimeMillis();
                for (Map.Entry<String, String> entry : changed.entrySet()) {
                    PreparedStatement ps = entry.getValue() == null ? delete : upsert;
                    ps.setString(1, uuid.toString());
                    ps.setString(2, entry.getKey());
                    if (entry.getValue() != null) {
                        ps.setString(3, entry.getValue());
                        ps.setLong(4, now);
                    }
                    ps.addBatch();
                }
                upsert.executeBatch();
                delete.executeBatch();
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Profile save failed · " + uuid, ex);
        }
    }
}
