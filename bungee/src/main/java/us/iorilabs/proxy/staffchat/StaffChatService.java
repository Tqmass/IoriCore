package us.iorilabs.proxy.staffchat;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.proxy.config.CommandsConfig;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.staff.StaffGroups;
import us.iorilabs.proxy.utilities.ColorUtil;
import us.iorilabs.proxy.utilities.TextNames;

public final class StaffChatService {

    private static final int MAX_DISCORD_LENGTH = 256;

    private final ProxyPlatform platform;
    private final RedisService redis;
    private final LanguageManager language;
    private final String proxyId;
    private final String sendPermission;
    private final String receivePermission;
    private final StaffGroups staffGroups;
    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();
    private volatile StaffChatDiscordSink discordSink;

    public StaffChatService(
        ProxyPlatform platform,
        RedisService redis,
        LanguageManager language,
        String proxyId,
        CommandsConfig commands,
        StaffGroups staffGroups
    ) {
        this.platform = platform;
        this.redis = redis;
        this.language = language;
        this.proxyId = proxyId;
        this.sendPermission = commands.permission("staffchat_send");
        this.receivePermission = commands.permission("staffchat_receive");
        this.staffGroups = staffGroups;
        redis.subscribe(ProxyEventType.STAFFCHAT_MESSAGE.id(), this::onRemote);
    }

    public void discordSink(StaffChatDiscordSink sink) {
        this.discordSink = sink;
    }

    @FunctionalInterface
    public interface StaffChatDiscordSink {
        void accept(String player, String rank, String server, String message);
    }

    public boolean isToggled(UUID uuid) {
        return toggled.contains(uuid);
    }

    public boolean toggle(UUID uuid) {
        if (toggled.contains(uuid)) {
            toggled.remove(uuid);
            return false;
        }

        toggled.add(uuid);
        return true;
    }

    public void untoggle(UUID uuid) {
        toggled.remove(uuid);
    }

    public boolean interceptChat(ProxyPlayer player, String message) {
        if (!toggled.contains(player.uuid())) return false;
        if (!player.hasPermission(sendPermission)) return false;

        send(player, message);
        return true;
    }

    public void send(ProxyPlayer player, String message) {
        if (!player.hasPermission(sendPermission)) return;

        String rank = resolveRank(player);
        broadcastLocal(format(rank, player.name(), player.currentServer(), message));
        forwardToDiscord(player.name(), rank, player.currentServer(), message);
        publish(NetworkEventKeys.SOURCE_PROXY, player.name(), rank, player.currentServer(), message);
    }

    public void fromDiscord(String author, String message) {
        if (message == null || message.isBlank()) return;

        String clean = message.replaceAll("\\s+", " ").trim();
        if (clean.length() > MAX_DISCORD_LENGTH) clean = clean.substring(0, MAX_DISCORD_LENGTH);
        String name = author == null || author.isBlank() ? "Discord" : author;

        broadcastLocal(formatDiscord(name, clean));
        publish(NetworkEventKeys.SOURCE_DISCORD, name, "", "", clean);
    }

    private void publish(String source, String player, String rank, String server, String message) {
        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.SOURCE, source);
        data.addProperty("player", player);
        data.addProperty("rank", rank);
        data.addProperty("server", server);
        data.addProperty("message", message);
        redis.publish(new RedisEvent(ProxyEventType.STAFFCHAT_MESSAGE.id(), proxyId, data));
    }

    private void onRemote(RedisEvent event) {
        if (proxyId.equals(event.originProxyId())) return;

        JsonObject data = event.data();
        String source = read(data, NetworkEventKeys.SOURCE, NetworkEventKeys.SOURCE_PROXY);
        String player = read(data, "player", "?");
        String rank = read(data, "rank", "");
        String server = read(data, "server", "");
        String message = read(data, "message", "");

        if (NetworkEventKeys.SOURCE_DISCORD.equals(source)) {
            broadcastLocal(formatDiscord(player, message));
            return;
        }

        if (NetworkEventKeys.SOURCE_PROXY.equals(source)) {
            broadcastLocal(format(rank, player, server, message));
        }
        forwardToDiscord(player, rank, server, message);
    }

    private void forwardToDiscord(String player, String rank, String server, String message) {
        StaffChatDiscordSink sink = discordSink;
        if (sink == null) return;
        try {
            sink.accept(player, rank, server, message);
        } catch (RuntimeException ignored) {}
    }

    private static String read(JsonObject data, String key, String fallback) {
        return data.has(key) && !data.get(key).isJsonNull() ? data.get(key).getAsString() : fallback;
    }

    private String formatDiscord(String player, String message) {
        return language.raw(
            "staffchat.format-discord",
            Map.of(
                "player",
                ColorUtil.escapeUser(player),
                "message",
                ColorUtil.escapeTags(message),
                "rank",
                "Discord",
                "server",
                "Discord"
            )
        );
    }

    private String resolveRank(ProxyPlayer player) {
        if (staffGroups == null) return "";

        // Solo prefijo LuckPerms — si no hay, no inventar rango.
        String display = staffGroups.displayRank(player);
        return display == null ? "" : display.trim();
    }

    private String format(String rank, String player, String server, String message) {
        String key = rank == null || rank.isBlank() ? "staffchat.format_plain" : "staffchat.format";
        return language.raw(
            key,
            Map.of(
                "rank",
                rank == null ? "" : rank,
                "player",
                player,
                "server",
                TextNames.displayServer(server == null || server.isBlank() ? "?" : server),
                "message",
                ColorUtil.escapeTags(message)
            )
        );
    }

    private void broadcastLocal(String formatted) {
        for (ProxyPlayer online : platform.onlinePlayers()) {
            if (online.hasPermission(receivePermission)) {
                online.sendMessage(formatted);
            }
        }
    }
}
