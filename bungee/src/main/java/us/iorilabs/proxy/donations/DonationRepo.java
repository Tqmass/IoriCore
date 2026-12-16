package us.iorilabs.proxy.donations;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.database.StorageService;

@RequiredArgsConstructor
public final class DonationRepo {

    private final StorageService storage;

    public boolean available() {
        return storage != null && storage.isConnected() && storage.mysql().isPresent();
    }

    public boolean save(Purchase purchase) throws SQLException {
        try (
            Connection connection = connection();
            PreparedStatement ps = connection.prepareStatement(
                "INSERT IGNORE INTO ip_donations (external_id, player_name, package_name, cents, mode, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?)"
            )
        ) {
            ps.setString(1, cut(purchase.id(), 64));
            ps.setString(2, cut(purchase.player(), 32));
            ps.setString(3, cut(purchase.pack(), 255));
            ps.setLong(4, purchase.cents());
            ps.setString(5, cut(purchase.mode(), 64));
            ps.setLong(6, purchase.at());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean remove(String id) throws SQLException {
        try (
            Connection connection = connection();
            PreparedStatement ps = connection.prepareStatement("DELETE FROM ip_donations WHERE external_id = ?")
        ) {
            ps.setString(1, cut(id, 64));
            return ps.executeUpdate() > 0;
        }
    }

    public long totalSince(long since) throws SQLException {
        try (
            Connection connection = connection();
            PreparedStatement ps = connection.prepareStatement(
                "SELECT COALESCE(SUM(cents), 0) FROM ip_donations WHERE created_at >= ?"
            )
        ) {
            ps.setLong(1, since);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private Connection connection() throws SQLException {
        return storage
            .mysql()
            .orElseThrow(() -> new SQLException("no database"))
            .connection();
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
