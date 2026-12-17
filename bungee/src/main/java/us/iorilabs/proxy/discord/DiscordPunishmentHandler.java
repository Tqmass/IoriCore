package us.iorilabs.proxy.discord;

import com.google.gson.JsonObject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.database.mysql.MySqlStorageService;
import us.iorilabs.proxy.discord.enums.DiscordPunishmentType;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.ProfileLookup;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.punishment.BanCheckService;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.utilities.DurationParser;

public final class DiscordPunishmentHandler {

    private final ProxyPlatform platform;
    private final StorageService storage;
    private final RedisService redis;
    private final BanCheckService banCheck;
    private final ProxyLogger logger;
    private final LanguageManager language;
    private final String proxyId;

    public DiscordPunishmentHandler(
        ProxyPlatform platform,
        StorageService storage,
        RedisService redis,
        BanCheckService banCheck,
        ProxyLogger logger,
        LanguageManager language,
        String proxyId
    ) {
        this.platform = platform;
        this.storage = storage;
        this.redis = redis;
        this.banCheck = banCheck;
        this.logger = logger;
        this.language = language;
        this.proxyId = proxyId;
    }

    public Result apply(
        DiscordPunishmentType type,
        ProfileLookup.Known resolved,
        String durationRaw,
        String reason,
        String actor
    ) {
        if (type == null || resolved == null) return Result.fail("ERROR");

        String sanitizedReason = sanitizeReason(reason);
        long durationMillis = 0L;
        if (type.requiresDuration()) {
            try {
                durationMillis = DurationParser.parseMillis(durationRaw);
            } catch (RuntimeException ex) {
                return Result.fail("INVALID-DURATION");
            }
            if (durationMillis <= 0L) return Result.fail("INVALID-DURATION");
        }
        if (redis == null || !redis.isConnected()) return Result.fail("PUNISH-UNAVAILABLE");

        long now = System.currentTimeMillis();
        long expiresAt = type.requiresDuration() ? now + durationMillis : 0L;
        String durationLabel = type.requiresDuration()
            ? DurationParser.format(durationMillis)
            : type == DiscordPunishmentType.BAN
              ? "Permanent"
              : "—";

        if (type.disconnect() || type == DiscordPunishmentType.KICK) {
            platform.kickPlayer(
                resolved.uuid(),
                language.raw(
                    "punishments.discord-kick",
                    Map.of("type", type.name(), "reason", sanitizedReason, "expires", durationLabel)
                )
            );
        }

        if (banCheck != null && (type == DiscordPunishmentType.BAN || type == DiscordPunishmentType.TEMPBAN)) {
            banCheck.invalidate(resolved.uuid());
        }

        publishRedis(type, resolved, actor, sanitizedReason, expiresAt, type != DiscordPunishmentType.KICK);
        logger.module("Discord", "punishment &f" + type.name() + " &7→ &f" + resolved.name() + " &7by &f" + actor);

        return Result.ok(
            resolved.name(),
            resolved.uuid(),
            type,
            sanitizedReason,
            durationLabel,
            actor == null || actor.isBlank() ? "Discord" : actor
        );
    }

    private void publishRedis(
        DiscordPunishmentType type,
        ProfileLookup.Known target,
        String actor,
        String reason,
        long expiresAt,
        boolean persist
    ) {
        if (redis == null) return;

        JsonObject data = new JsonObject();
        data.addProperty("type", type.sqlType());
        data.addProperty("target_uuid", target.uuid().toString());
        data.addProperty("target_name", target.name());
        data.addProperty("actor", actor == null ? "Discord" : actor);
        data.addProperty("reason", reason);
        data.addProperty("expires_at", expiresAt);
        data.addProperty("persist", persist);
        redis.publish(new RedisEvent(ProxyEventType.PUNISHMENT_APPLIED.id(), proxyId, data));
    }

    public Optional<List<Entry>> history(UUID target) {
        Optional<MySqlStorageService> mysql = storage == null ? Optional.empty() : storage.mysql();
        if (mysql.isEmpty() || !storage.isConnected()) return Optional.empty();

        List<Entry> out = new ArrayList<>();
        try (
            Connection connection = mysql.get().connection();
            PreparedStatement ps = connection.prepareStatement(
                "SELECT id, type, status, actor_name, reason, created_at, expires_at, revoked_by FROM ic_punishments " +
                    "WHERE target_uuid = ? ORDER BY created_at DESC, id DESC LIMIT 15"
            )
        ) {
            ps.setString(1, target.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String status = rs.getString(3);
                    long expiresAt = rs.getLong(7);
                    boolean expired = expiresAt > 0L && expiresAt <= System.currentTimeMillis();
                    out.add(
                        new Entry(
                            rs.getLong(1),
                            rs.getString(2),
                            rs.getString(4) == null ? "Console" : rs.getString(4),
                            rs.getString(5) == null ? "" : rs.getString(5),
                            rs.getLong(6),
                            "ACTIVE".equals(status) && !expired && !"KICK".equals(rs.getString(2)),
                            "REVOKED".equals(status),
                            rs.getString(8) == null ? "?" : rs.getString(8)
                        )
                    );
                }
            }
        } catch (SQLException ex) {
            logger.warn("Discord punishment history failed: " + ex.getMessage());
            return Optional.empty();
        }
        return Optional.of(out);
    }

    public int revoke(ProfileLookup.Known target, String type, String actor) {
        Optional<MySqlStorageService> mysql = storage == null ? Optional.empty() : storage.mysql();
        if (mysql.isEmpty() || !storage.isConnected()) return -1;

        int revoked;
        try (
            Connection connection = mysql.get().connection();
            PreparedStatement ps = connection.prepareStatement(
                "UPDATE ic_punishments SET status = 'REVOKED', revoked_by = ?, revoked_at = ? " +
                    "WHERE target_uuid = ? AND status = 'ACTIVE' AND type IN (?, ?) ORDER BY id DESC" +
                    ("WARN".equals(type) ? " LIMIT 1" : "")
            )
        ) {
            ps.setString(1, truncate(actor, 32));
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, target.uuid().toString());
            ps.setString(4, type);
            ps.setString(5, "TEMP" + type);
            revoked = ps.executeUpdate();
        } catch (SQLException ex) {
            logger.warn("Discord punishment revoke failed: " + ex.getMessage());
            return -1;
        }

        if (revoked > 0 && redis != null) {
            JsonObject data = new JsonObject();
            data.addProperty("uuid", target.uuid().toString());
            data.addProperty("type", type);
            redis.publish(new RedisEvent(ProxyEventType.PUNISHMENT_INVALIDATE.id(), proxyId, data));
        }
        return revoked;
    }

    private String sanitizeReason(String reason) {
        if (reason == null || reason.isBlank()) return language.raw("punishments.ban.no_reason");
        return truncate(reason.trim(), 512);
    }

    private static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }

    public record Entry(
        long id,
        String type,
        String actor,
        String reason,
        long createdAt,
        boolean active,
        boolean revoked,
        String revokedBy
    ) {}

    public record Result(
        boolean success,
        String error,
        String player,
        UUID uuid,
        DiscordPunishmentType type,
        String reason,
        String duration,
        String actor
    ) {
        public static Result ok(
            String player,
            UUID uuid,
            DiscordPunishmentType type,
            String reason,
            String duration,
            String actor
        ) {
            return new Result(true, null, player, uuid, type, reason, duration, actor);
        }

        public static Result fail(String error) {
            return new Result(false, error, null, null, null, null, null, null);
        }

        public Map<String, String> placeholders() {
            return Map.of(
                "player",
                player == null ? "?" : player,
                "uuid",
                uuid == null ? "?" : uuid.toString(),
                "type",
                type == null ? "?" : type.name(),
                "reason",
                reason == null ? "?" : reason,
                "duration",
                duration == null ? "—" : duration,
                "actor",
                actor == null ? "Discord" : actor
            );
        }
    }
}
