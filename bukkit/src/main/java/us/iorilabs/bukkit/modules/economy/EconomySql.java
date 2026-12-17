package us.iorilabs.bukkit.modules.economy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import us.iorilabs.api.storage.SqlStorage;

public final class EconomySql {

    private final SqlStorage storage;
    private final Logger logger;
    private final boolean persist;

    public EconomySql(SqlStorage storage, Logger logger, boolean persist) {
        this.storage = storage;
        this.logger = logger;
        this.persist = persist;
    }

    public double load(UUID uuid, double fallback) {
        if (!persist || uuid == null || storage == null || !storage.isConnected()) return fallback;

        try (
            Connection connection = storage.connection();
            PreparedStatement ps = connection.prepareStatement("SELECT balance FROM ic_balances WHERE player_uuid = ?")
        ) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getDouble("balance");
            }
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Economy SQL load failed · " + uuid, ex);
        }
        return fallback;
    }

    public Map<UUID, Double> loadAll(List<UUID> players) {
        Map<UUID, Double> out = new HashMap<>();
        if (players.isEmpty() || !usable(players.get(0))) return out;

        String marks = String.join(",", Collections.nCopies(players.size(), "?"));
        try (
            Connection connection = storage.connection();
            PreparedStatement ps = connection.prepareStatement(
                "SELECT player_uuid, balance FROM ic_balances WHERE player_uuid IN (" + marks + ")"
            )
        ) {
            for (int i = 0; i < players.size(); i++) ps.setString(i + 1, players.get(i).toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.put(UUID.fromString(rs.getString("player_uuid")), rs.getDouble("balance"));
            }
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Economy SQL refresh failed", ex);
        }
        return out;
    }

    public void save(UUID uuid, double balance) {
        if (!usable(uuid)) return;

        try (
            Connection connection = storage.connection();
            PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO ic_balances (player_uuid, balance) VALUES (?, ?) " +
                    "ON DUPLICATE KEY UPDATE balance = VALUES(balance)"
            )
        ) {
            ps.setString(1, uuid.toString());
            ps.setDouble(2, balance);
            ps.executeUpdate();
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Economy SQL save failed · " + uuid, ex);
        }
    }

    public void add(UUID uuid, double amount, double startingBalance) {
        if (!usable(uuid)) return;

        try (
            Connection connection = storage.connection();
            PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO ic_balances (player_uuid, balance) VALUES (?, ?) " +
                    "ON DUPLICATE KEY UPDATE balance = balance + ?"
            )
        ) {
            ps.setString(1, uuid.toString());
            ps.setDouble(2, startingBalance + amount);
            ps.setDouble(3, amount);
            ps.executeUpdate();
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Economy SQL deposit failed · " + uuid, ex);
        }
    }

    public boolean take(UUID uuid, double amount, double startingBalance) {
        if (!usable(uuid)) return false;

        try (Connection connection = storage.connection()) {
            try (
                PreparedStatement seed = connection.prepareStatement(
                    "INSERT IGNORE INTO ic_balances (player_uuid, balance) VALUES (?, ?)"
                )
            ) {
                seed.setString(1, uuid.toString());
                seed.setDouble(2, startingBalance);
                seed.executeUpdate();
            }
            try (
                PreparedStatement ps = connection.prepareStatement(
                    "UPDATE ic_balances SET balance = balance - ? WHERE player_uuid = ? AND balance >= ?"
                )
            ) {
                ps.setDouble(1, amount);
                ps.setString(2, uuid.toString());
                ps.setDouble(3, amount);
                return ps.executeUpdate() == 1;
            }
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Economy SQL withdraw failed · " + uuid, ex);
            return false;
        }
    }

    public boolean usable(UUID uuid) {
        return persist && uuid != null && storage != null && storage.isConnected();
    }
}
