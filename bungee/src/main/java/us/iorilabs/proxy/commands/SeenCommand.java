package us.iorilabs.proxy.commands;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.player.PlayerData;
import us.iorilabs.proxy.player.PlayerPresence;
import us.iorilabs.proxy.player.ProfileLookup;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.player.arrival.CountryService;
import us.iorilabs.proxy.utilities.DurationParser;
import us.iorilabs.proxy.utilities.TextNames;

public final class SeenCommand implements ProxyCommand {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(
        ZoneId.systemDefault()
    );

    private final IoriProxy proxy;
    private final ProfileLookup lookup;

    public SeenCommand(IoriProxy proxy) {
        this.proxy = proxy;
        this.lookup = new ProfileLookup(proxy.storage(), proxy.logger());
    }

    @Override
    public String name() {
        return "seen";
    }

    @Override
    public List<String> aliases() {
        return List.of("inspect", "info");
    }

    @Override
    public String permission() {
        return proxy.configs().commands().permission("seen");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (args.length < 1) {
            source.sendMessage(proxy.language().raw("seen.usage"));
            return;
        }

        proxy
            .platform()
            .asyncExecutor()
            .execute(() -> show(source, args[0]));
    }

    private void show(CommandSource source, String targetName) {
        boolean showIp = source.hasPermission(proxy.configs().commands().permission("seen-ipaddress"));

        Optional<ProxyPlayer> online = proxy.platform().findPlayerByName(targetName);
        final UUID uuid;
        final String name;
        String server = "";
        boolean isOnline;
        String ip = "—";

        if (online.isPresent()) {
            ProxyPlayer player = online.get();
            uuid = player.uuid();
            name = player.name();
            server = player.currentServer();
            isOnline = true;
            ip = player.ipAddress().orElse("—");
        } else {
            Optional<PlayerPresence> presence = proxy.presence().findByName(targetName);
            if (presence.isPresent()) {
                uuid = presence.get().uuid();
                name = presence.get().name();
                server = presence.get().server();
                isOnline = true;
            } else {
                Optional<ProfileLookup.Known> known = lookup.findByName(targetName);
                if (known.isEmpty()) {
                    source.sendMessage(proxy.language().raw("general.player_not_found", Map.of("player", targetName)));
                    return;
                }
                uuid = known.get().uuid();
                name = known.get().name();
                isOnline = false;
            }

            if (proxy.playerData() != null) {
                ip = proxy.playerData().lastIp(uuid).orElse("—");
            }
        }

        String status = resolveStatus(uuid, name, isOnline);
        PlayerData data = proxy
            .playerData()
            .get(uuid)
            .orElseGet(() -> new PlayerData(uuid, name));
        long playtime = proxy.playtime() == null ? 0L : proxy.playtime().totalMillis(uuid);

        for (String line : proxy.language().rawList("seen.header", Map.of("player", name))) {
            source.sendMessage(line);
        }

        source.sendMessage(proxy.language().raw("seen.line_uuid", Map.of("uuid", uuid.toString())));

        if (showIp) source.sendMessage(proxy.language().raw("seen.line_ip", Map.of("ip", ip)));

        source.sendMessage(
            proxy
                .language()
                .raw(
                    "seen.line_country",
                    Map.of(
                        "country",
                        CountryService.displayName(data.country(), proxy.configs().settings().language()),
                        "code",
                        data.country() == null ? "-" : data.country()
                    )
                )
        );
        source.sendMessage(proxy.language().raw("seen.line_account", Map.of("account", accountLabel(data))));
        source.sendMessage(
            proxy
                .language()
                .raw(
                    "seen.line_joins",
                    Map.of("joins", String.valueOf(data.joins()), "number", String.valueOf(data.joinNumber()))
                )
        );
        source.sendMessage(proxy.language().raw("seen.line_name", Map.of("player", name)));
        source.sendMessage(proxy.language().raw("seen.line_status", Map.of("status", status)));

        String serverDisplay = TextNames.displayServer(server == null || server.isBlank() ? "?" : server);
        if (isOnline) {
            source.sendMessage(proxy.language().raw("seen.line_server_online", Map.of("server", serverDisplay)));
        } else if (server != null && !server.isBlank()) {
            source.sendMessage(proxy.language().raw("seen.line_server_offline", Map.of("server", serverDisplay)));
        }

        source.sendMessage(proxy.language().raw("seen.line_first", Map.of("when", formatWhen(data.firstJoin()))));
        source.sendMessage(proxy.language().raw("seen.line_last", Map.of("when", formatWhen(data.lastJoin()))));
        source.sendMessage(proxy.language().raw("seen.line_playtime_label"));
        source.sendMessage(
            proxy.language().raw("seen.playtime_network", Map.of("time", DurationParser.format(playtime)))
        );

        if (proxy.playtime() != null) {
            for (Map.Entry<String, Long> entry : proxy.playtime().serverMillis(uuid).entrySet()) {
                source.sendMessage(
                    proxy
                        .language()
                        .raw(
                            "seen.server_entry",
                            Map.of(
                                "server",
                                TextNames.displayServer(entry.getKey()),
                                "time",
                                DurationParser.format(entry.getValue())
                            )
                        )
                );
            }
        }

        for (String line : proxy.language().rawList("seen.footer")) {
            source.sendMessage(line);
        }
    }

    private String accountLabel(PlayerData data) {
        if (data.accountType() == null) return "?";
        String label = proxy.language().raw("seen.account_" + data.accountType().toLowerCase(Locale.ROOT));
        return data.device() == null ? label : label + " (" + data.device() + ")";
    }

    private String resolveStatus(UUID uuid, String name, boolean isOnline) {
        if (proxy.blacklist() != null && proxy.blacklist().enabled() && proxy.blacklist().isBlacklisted(uuid, name)) {
            return proxy.language().raw("seen.status_blacklisted");
        }

        if (proxy.banCheck() != null && proxy.banCheck().denyJoinMessage(uuid, null).isPresent()) {
            return proxy.language().raw("seen.status_banned");
        }
        return isOnline ? proxy.language().raw("seen.status_online") : proxy.language().raw("seen.status_offline");
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length != 1) return List.of();

        String prefix = args[0].toLowerCase(Locale.ROOT);
        return proxy
            .platform()
            .onlinePlayers()
            .stream()
            .map(ProxyPlayer::name)
            .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix))
            .toList();
    }

    private static String formatWhen(long epochMs) {
        if (epochMs <= 0L) return "—";

        return WHEN.format(Instant.ofEpochMilli(epochMs));
    }
}
