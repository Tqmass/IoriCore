package us.iorilabs.proxy.helpop;

import com.google.gson.JsonObject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import us.iorilabs.proxy.config.CommandsConfig;
import us.iorilabs.proxy.config.HelpOpConfig;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.database.mysql.MySqlStorageService;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.server.PresenceService;
import us.iorilabs.proxy.utilities.ColorUtil;
import us.iorilabs.proxy.utilities.ShortId;
import us.iorilabs.proxy.utilities.TextNames;
import us.iorilabs.proxy.webhooks.WebhookRegistry;

public final class HelpOpService {

    private static final String MESSAGE_SLOT = "{iori:helpop-message}";
    private static final String KIND_STAFF = "STAFF";
    private static final String KIND_PLAYER = "PLAYER";
    private static final String KIND_CLOSE = "CLOSE";

    private final ProxyPlatform platform;
    private final RedisService redis;
    private final LanguageManager language;
    private final WebhookRegistry webhooks;
    private final PresenceService presence;
    private final StorageService storage;
    private final ProxyLogger logger;
    private final CommandsConfig commands;
    private final String proxyId;
    private final Map<String, HelpOpTicket> byId = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownMs = new ConcurrentHashMap<>();
    private HelpOpConfig helpOpConfig;

    public HelpOpService(
        ProxyPlatform platform,
        RedisService redis,
        LanguageManager language,
        WebhookRegistry webhooks,
        PresenceService presence,
        StorageService storage,
        ProxyLogger logger,
        CommandsConfig commands,
        String proxyId,
        HelpOpConfig helpOpConfig
    ) {
        this.platform = platform;
        this.redis = redis;
        this.language = language;
        this.webhooks = webhooks;
        this.presence = presence;
        this.storage = storage;
        this.logger = logger;
        this.commands = commands;
        this.proxyId = proxyId;
        this.helpOpConfig = helpOpConfig;
        redis.subscribe(ProxyEventType.HELPOP_CREATED.id(), this::onRemoteCreated);
        redis.subscribe(ProxyEventType.HELPOP_REPLY.id(), this::onRemoteReply);
    }

    public void reloadConfig(HelpOpConfig helpOpConfig) {
        this.helpOpConfig = helpOpConfig;
    }

    public Optional<Long> cooldownRemainingSeconds(UUID uuid) {
        Long last = cooldownMs.get(uuid);
        if (last == null) return Optional.empty();

        long cooldown = helpOpConfig.cooldownSeconds() * 1000L;
        long elapsed = System.currentTimeMillis() - last;
        if (elapsed >= cooldown) return Optional.empty();

        return Optional.of((cooldown - elapsed + 999) / 1000);
    }

    public Optional<HelpOpTicket> create(ProxyPlayer player, String message) {
        Optional<Long> cd = cooldownRemainingSeconds(player.uuid());
        if (cd.isPresent()) return Optional.empty();

        String id = ShortId.next(5, byId::containsKey);
        String server = player.currentServer() == null ? "unknown" : player.currentServer();
        HelpOpTicket ticket = new HelpOpTicket(
            id,
            player.uuid(),
            player.name(),
            message,
            server,
            System.currentTimeMillis(),
            true
        );
        byId.put(id, ticket);
        cooldownMs.put(player.uuid(), System.currentTimeMillis());
        persistAsync(ticket);
        notifyStaff(ticket);
        publishCreated(ticket);
        fireWebhook(ticket);
        return Optional.of(ticket);
    }

    public Optional<HelpOpTicket> find(String id) {
        return Optional.ofNullable(byId.get(ShortId.normalize(id)));
    }

    public boolean owns(ProxyPlayer player, String id) {
        HelpOpTicket ticket = byId.get(ShortId.normalize(id));
        return ticket != null && ticket.playerUuid().equals(player.uuid());
    }

    public boolean reply(ProxyPlayer sender, String id, String message) {
        HelpOpTicket ticket = byId.get(ShortId.normalize(id));
        if (ticket == null || !ticket.open()) return false;

        boolean owner = ticket.playerUuid().equals(sender.uuid());
        share(ticket, owner ? KIND_PLAYER : KIND_STAFF, sender.name(), message);
        return true;
    }

    public boolean close(ProxyPlayer actor, String id) {
        HelpOpTicket ticket = byId.get(ShortId.normalize(id));
        if (ticket == null || !ticket.open()) return false;

        share(ticket, KIND_CLOSE, actor.name(), "");
        persistAsync(ticket);
        return true;
    }

    private void share(HelpOpTicket ticket, String kind, String from, String message) {
        deliver(ticket, kind, from, message);
        JsonObject data = new JsonObject();
        data.addProperty("id", ticket.id());
        data.addProperty("kind", kind);
        data.addProperty("from", from);
        data.addProperty("message", message);
        redis.publish(new RedisEvent(ProxyEventType.HELPOP_REPLY.id(), proxyId, data));
    }

    public boolean moveStaffToTicket(ProxyPlayer staff, String id) {
        HelpOpTicket ticket = byId.get(ShortId.normalize(id));
        if (ticket == null) return false;

        Optional<String> server = presence.findByName(ticket.playerName()).map(p -> p.server());
        if (server.isEmpty()) {
            server = platform.findPlayerByUuid(ticket.playerUuid()).map(ProxyPlayer::currentServer);
        }

        if (server.isEmpty() || server.get().isBlank()) return false;

        return platform.connectPlayer(staff.uuid(), server.get());
    }

    private void deliver(HelpOpTicket ticket, String kind, String from, String message) {
        Map<String, String> ph = Map.of(
            "id",
            ticket.id(),
            "player",
            ticket.playerName(),
            "staff",
            from,
            "message",
            MESSAGE_SLOT
        );
        Optional<ProxyPlayer> owner = platform.findPlayerByUuid(ticket.playerUuid());
        String staffPermission = commands.permission("request_receive");

        if (KIND_CLOSE.equals(kind)) {
            ticket.close();
            owner.ifPresent(player -> player.sendMessage(language.rawFor(player, "helpop.closed", ph)));
            for (ProxyPlayer online : platform.onlinePlayers()) {
                if (online.uuid().equals(ticket.playerUuid()) || !online.hasPermission(staffPermission)) continue;
                online.sendMessage(language.rawFor(online, "helpop.closed", ph));
            }
            return;
        }

        boolean fromStaff = KIND_STAFF.equals(kind);
        owner.ifPresent(player -> {
            Component line = line(player, fromStaff ? "helpop.replied" : "helpop.replied_self", ph, message);
            player.sendMessage(fromStaff ? withButtons(player, line, ticket, false) : line);
        });
        for (ProxyPlayer online : platform.onlinePlayers()) {
            if (online.uuid().equals(ticket.playerUuid()) || !online.hasPermission(staffPermission)) continue;
            Component line = line(online, fromStaff ? "helpop.thread_staff" : "helpop.thread_player", ph, message);
            online.sendMessage(fromStaff ? line : withButtons(online, line, ticket, true));
        }
    }

    private void notifyStaff(HelpOpTicket ticket) {
        String perm = commands.permission("request_receive");
        Map<String, String> ph = Map.of(
            "id",
            ticket.id(),
            "player",
            ticket.playerName(),
            "message",
            MESSAGE_SLOT,
            "server",
            TextNames.displayServer(ticket.server())
        );
        for (ProxyPlayer online : platform.onlinePlayers()) {
            if (!online.hasPermission(perm)) continue;

            for (String line : language.rawList("helpop.notify_title", ph, online.protocolVersion())) {
                online.sendMessage(line);
            }
            Component body = line(online, "helpop.notify_line", ph, ticket.message());
            online.sendMessage(withButtons(online, body, ticket, true));
        }
    }

    // ~ El texto del jugador entra como texto plano: nunca se interpreta como colores ni etiquetas.
    private Component line(ProxyPlayer viewer, String key, Map<String, String> ph, String message) {
        return ColorUtil.parse(language.rawFor(viewer, key, ph)).replaceText(
            TextReplacementConfig.builder().matchLiteral(MESSAGE_SLOT).replacement(Component.text(message)).build()
        );
    }

    private Component withButtons(ProxyPlayer viewer, Component line, HelpOpTicket ticket, boolean staff) {
        Component out = line
            .append(Component.space())
            .append(button(viewer, "reply", ClickEvent.suggestCommand("/request reply " + ticket.id() + " ")));
        if (staff) {
            out = out
                .append(Component.space())
                .append(button(viewer, "move", ClickEvent.runCommand("/request move " + ticket.id())));
        }
        return out
            .append(Component.space())
            .append(button(viewer, "close", ClickEvent.runCommand("/request close " + ticket.id())));
    }

    private Component button(ProxyPlayer viewer, String name, ClickEvent click) {
        return ColorUtil.parse(language.rawFor(viewer, "helpop." + name + "_button"))
            .clickEvent(click)
            .hoverEvent(HoverEvent.showText(ColorUtil.parse(language.rawFor(viewer, "helpop." + name + "_hover"))));
    }

    private void publishCreated(HelpOpTicket ticket) {
        JsonObject data = new JsonObject();
        data.addProperty("id", ticket.id());
        data.addProperty("player_uuid", ticket.playerUuid().toString());
        data.addProperty("player", ticket.playerName());
        data.addProperty("message", ticket.message());
        data.addProperty("server", ticket.server());
        data.addProperty("created_at", ticket.createdAt());
        redis.publish(new RedisEvent(ProxyEventType.HELPOP_CREATED.id(), proxyId, data));
    }

    private void onRemoteCreated(RedisEvent event) {
        if (proxyId.equals(event.originProxyId())) return;

        JsonObject data = event.data();
        HelpOpTicket ticket = new HelpOpTicket(
            data.get("id").getAsString(),
            UUID.fromString(data.get("player_uuid").getAsString()),
            data.get("player").getAsString(),
            data.get("message").getAsString(),
            data.get("server").getAsString(),
            data.has("created_at") ? data.get("created_at").getAsLong() : System.currentTimeMillis(),
            true
        );
        byId.put(ticket.id(), ticket);
        notifyStaff(ticket);
    }

    private void onRemoteReply(RedisEvent event) {
        if (proxyId.equals(event.originProxyId())) return;

        JsonObject data = event.data();
        if (!data.has("id") || !data.has("kind")) return;

        HelpOpTicket ticket = byId.get(ShortId.normalize(data.get("id").getAsString()));
        if (ticket == null) return;
        deliver(
            ticket,
            data.get("kind").getAsString(),
            data.has("from") ? data.get("from").getAsString() : "Staff",
            data.has("message") ? data.get("message").getAsString() : ""
        );
    }

    private void fireWebhook(HelpOpTicket ticket) {
        webhooks.send(
            "request",
            Map.of(
                "id",
                ticket.id(),
                "player",
                ticket.playerName(),
                "server",
                ticket.server(),
                "message",
                ticket.message()
            )
        );
    }

    private void persistAsync(HelpOpTicket ticket) {
        Optional<MySqlStorageService> mysql = storage.mysql();
        if (mysql.isEmpty() || !mysql.get().isConnected()) return;

        platform.asyncExecutor().execute(() -> {
            try {
                mysql.get().call(connection -> {
                    try {
                        insert(connection, ticket);
                    } catch (SQLException ex) {
                        throw new RuntimeException(ex);
                    }

                    return null;
                });
            } catch (SQLException ex) {
                logger.error("Failed persisting helpop " + ticket.id(), ex);
            }
        });
    }

    private void insert(Connection connection, HelpOpTicket ticket) throws SQLException {
        String sql = """
        INSERT INTO ip_helpop (id, player_uuid, player_name, message, server, created_at, open_flag)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE message = VALUES(message), open_flag = VALUES(open_flag)
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, ticket.id());
            ps.setString(2, ticket.playerUuid().toString());
            ps.setString(3, ticket.playerName());
            ps.setString(4, ticket.message());
            ps.setString(5, ticket.server());
            ps.setLong(6, ticket.createdAt());
            ps.setBoolean(7, ticket.open());
            ps.executeUpdate();
        }
    }
}
