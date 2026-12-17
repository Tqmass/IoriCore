package us.iorilabs.proxy.discord.community;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.database.StorageService;

@RequiredArgsConstructor
public final class CommunitySql {

    private static final String GIVEAWAY =
        "SELECT id, channel_id, message_id, prize, winners, host_id, ends_at, status FROM ip_giveaways ";
    private static final String TICKET =
        "SELECT id, channel_id, owner_id, category, claimed_by, opened_at, closed_by, rating, rating_comment, " +
        "log_message_id FROM ip_tickets ";

    private final StorageService storage;

    public boolean available() {
        return storage != null && storage.isConnected() && storage.mysql().isPresent();
    }

    public long createTicket(String ownerId, String category) throws SQLException {
        return insert(
            "INSERT INTO ip_tickets (owner_id, category, status, opened_at) VALUES (?, ?, 'OPEN', ?)",
            ownerId,
            category,
            System.currentTimeMillis()
        );
    }

    public void ticketChannel(long id, String channelId) throws SQLException {
        update("UPDATE ip_tickets SET channel_id = ? WHERE id = ?", channelId, id);
    }

    public void discardTicket(long id) throws SQLException {
        update("UPDATE ip_tickets SET status = 'DISCARDED' WHERE id = ?", id);
    }

    public boolean claimTicket(long id, String staffId) throws SQLException {
        String sql = "UPDATE ip_tickets SET claimed_by = ? WHERE id = ? AND status = 'OPEN' AND claimed_by IS NULL";
        return update(sql, staffId, id) > 0;
    }

    public boolean releaseTicket(long id) throws SQLException {
        return update("UPDATE ip_tickets SET claimed_by = NULL WHERE id = ? AND claimed_by IS NOT NULL", id) > 0;
    }

    public boolean rateTicket(long id, String ownerId, int rating, String comment) throws SQLException {
        String sql =
            "UPDATE ip_tickets SET rating = ?, rating_comment = ? WHERE id = ? AND owner_id = ? AND rating IS NULL";
        return update(sql, rating, comment, id, ownerId) > 0;
    }

    public void ticketLog(long id, String messageId) throws SQLException {
        update("UPDATE ip_tickets SET log_message_id = ? WHERE id = ?", messageId, id);
    }

    public Optional<Ticket> ticket(long id) throws SQLException {
        return tickets("WHERE id = ?", id).stream().findFirst();
    }

    public boolean closeTicket(long id, String closedBy) throws SQLException {
        String sql =
            "UPDATE ip_tickets SET status = 'CLOSED', closed_by = ?, closed_at = ? WHERE id = ? AND status = 'OPEN'";
        return update(sql, closedBy, System.currentTimeMillis(), id) > 0;
    }

    public Optional<Ticket> openTicket(String channelId) throws SQLException {
        return tickets("WHERE status = 'OPEN' AND channel_id = ?", channelId).stream().findFirst();
    }

    public List<Ticket> openTickets(String ownerId) throws SQLException {
        return tickets("WHERE status = 'OPEN' AND owner_id = ?", ownerId);
    }

    public long createGiveaway(String channelId, String prize, int winners, String hostId, long endsAt)
        throws SQLException {
        return insert(
            "INSERT INTO ip_giveaways (channel_id, prize, winners, host_id, ends_at, status) " +
                "VALUES (?, ?, ?, ?, ?, 'ACTIVE')",
            channelId,
            prize,
            winners,
            hostId,
            endsAt
        );
    }

    public void giveawayMessage(long id, String messageId) throws SQLException {
        update("UPDATE ip_giveaways SET message_id = ? WHERE id = ?", messageId, id);
    }

    public boolean finishGiveaway(long id, String status) throws SQLException {
        return update("UPDATE ip_giveaways SET status = ? WHERE id = ? AND status = 'ACTIVE'", status, id) > 0;
    }

    public Optional<Giveaway> giveaway(long id) throws SQLException {
        return giveaways("WHERE id = ?", id).stream().findFirst();
    }

    public List<Giveaway> dueGiveaways(long now) throws SQLException {
        return giveaways("WHERE status = 'ACTIVE' AND ends_at <= ?", now);
    }

    public boolean enter(long giveaway, String userId) throws SQLException {
        String sql = "INSERT IGNORE INTO ip_giveaway_entries (giveaway_id, user_id) VALUES (?, ?)";
        return update(sql, giveaway, userId) > 0;
    }

    public void leave(long giveaway, String userId) throws SQLException {
        update("DELETE FROM ip_giveaway_entries WHERE giveaway_id = ? AND user_id = ?", giveaway, userId);
    }

    public void won(long giveaway, String userId) throws SQLException {
        update("UPDATE ip_giveaway_entries SET won = 1 WHERE giveaway_id = ? AND user_id = ?", giveaway, userId);
    }

    public int entries(long giveaway) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ip_giveaway_entries WHERE giveaway_id = ?";
        return query(sql, rs -> rs.getInt(1), giveaway).get(0);
    }

    public List<String> candidates(long giveaway) throws SQLException {
        String sql = "SELECT user_id FROM ip_giveaway_entries WHERE giveaway_id = ? AND won = 0";
        return query(sql, rs -> rs.getString(1), giveaway);
    }

    private List<Ticket> tickets(String where, Object... args) throws SQLException {
        return query(
            TICKET + where,
            rs ->
                new Ticket(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5),
                    rs.getLong(6),
                    rs.getString(7),
                    rs.getInt(8),
                    rs.getString(9),
                    rs.getString(10)
                ),
            args
        );
    }

    private List<Giveaway> giveaways(String where, Object... args) throws SQLException {
        return query(
            GIVEAWAY + where,
            rs ->
                new Giveaway(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getInt(5),
                    rs.getString(6),
                    rs.getLong(7),
                    rs.getString(8)
                ),
            args
        );
    }

    private <T> List<T> query(String sql, Row<T> row, Object... args) throws SQLException {
        List<T> out = new ArrayList<>();
        try (Connection connection = connection(); PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(row.read(rs));
            }
        }
        return out;
    }

    private int update(String sql, Object... args) throws SQLException {
        try (Connection connection = connection(); PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, args);
            return ps.executeUpdate();
        }
    }

    private long insert(String sql, Object... args) throws SQLException {
        try (
            Connection connection = connection();
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
        ) {
            bind(ps, args);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new SQLException("no generated id");
    }

    private Connection connection() throws SQLException {
        return storage
            .mysql()
            .orElseThrow(() -> new SQLException("no database"))
            .connection();
    }

    private static void bind(PreparedStatement ps, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
    }

    @FunctionalInterface
    private interface Row<T> {
        T read(ResultSet rs) throws SQLException;
    }

    public record Ticket(
        long id,
        String channelId,
        String ownerId,
        String category,
        String claimedBy,
        long openedAt,
        String closedBy,
        int rating,
        String comment,
        String logMessageId
    ) {}

    public record Giveaway(
        long id,
        String channelId,
        String messageId,
        String prize,
        int winners,
        String hostId,
        long endsAt,
        String status
    ) {
        public boolean active() {
            return "ACTIVE".equals(status);
        }

        public boolean ended() {
            return "ENDED".equals(status);
        }
    }
}
