package us.iorilabs.proxy.discord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.ChunkingFilter;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.database.mysql.MySqlStorageService;
import us.iorilabs.proxy.discord.command.DiscordCommandRouter;
import us.iorilabs.proxy.discord.community.GiveawayService;
import us.iorilabs.proxy.discord.community.TicketService;
import us.iorilabs.proxy.discord.enums.DiscordChannelKey;
import us.iorilabs.proxy.discord.enums.DiscordPunishmentType;
import us.iorilabs.proxy.discord.link.DiscordLinkService;
import us.iorilabs.proxy.discord.link.DiscordLinkSql;
import us.iorilabs.proxy.discord.link.DiscordRoleSync;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.maintenance.MaintenanceService;
import us.iorilabs.proxy.platform.BackendServer;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.punishment.BanCheckService;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.staffchat.StaffChatService;
import us.iorilabs.proxy.utilities.ColorUtil;
import us.iorilabs.proxy.webhooks.WebhookFormat;
import us.iorilabs.proxy.webhooks.WebhookRegistry;

@Getter
@Accessors(fluent = true)
public final class DiscordBotService {

    private final ProxyPlatform platform;
    private final ProxyLogger logger;
    private final LanguageManager language;
    private final WebhookRegistry webhooks;
    private final MaintenanceService maintenance;
    private final StorageService storage;
    private final RedisService redis;
    private final BanCheckService banCheck;
    private final String proxyId;

    private volatile DiscordConfig config;
    private volatile StaffChatService staffChat;
    private volatile DiscordPunishmentHandler punishments;
    private volatile JDA jda;
    private final AtomicBoolean starting = new AtomicBoolean(false);
    private volatile DiscordCommandRouter router;
    private volatile DiscordLinkService links;
    private volatile DiscordRoleSync roles;
    private volatile TicketService tickets;
    private volatile GiveawayService giveaways;
    private final ConcurrentHashMap<String, String> staffChatWebhooks = new ConcurrentHashMap<>();

    public DiscordBotService(
        ProxyPlatform platform,
        ProxyLogger logger,
        LanguageManager language,
        WebhookRegistry webhooks,
        MaintenanceService maintenance,
        StorageService storage,
        RedisService redis,
        BanCheckService banCheck,
        String proxyId,
        DiscordConfig config
    ) {
        this.platform = platform;
        this.logger = logger;
        this.language = language;
        this.webhooks = webhooks;
        this.maintenance = maintenance;
        this.storage = storage;
        this.redis = redis;
        this.banCheck = banCheck;
        this.proxyId = proxyId;
        this.config = config;
        this.punishments = new DiscordPunishmentHandler(platform, storage, redis, banCheck, logger, language, proxyId);
    }

    public void bindCommands(DiscordCommandRouter router, DiscordRoleSync roles, DiscordLinkService links) {
        this.router = router;
        this.roles = roles;
        this.links = links;
        if (links != null) links.onUnlink(roles::clear);
    }

    public void bindCommunity(TicketService tickets, GiveawayService giveaways) {
        this.tickets = tickets;
        this.giveaways = giveaways;
    }

    public void bindStaffChat(StaffChatService staffChat) {
        this.staffChat = staffChat;
    }

    public void start() {
        stop();
        DiscordConfig cfg = config;
        if (cfg == null || !cfg.enabled()) {
            logger.module("Discord", "bot disabled");
            return;
        }
        if (!cfg.hasToken()) {
            logger.warn("Discord bot enabled but TOKEN is empty — fail soft");
            return;
        }
        if (!starting.compareAndSet(false, true)) return;

        platform.asyncExecutor().execute(() -> {
            try {
                JDABuilder builder = JDABuilder.createDefault(cfg.token())
                    .enableIntents(
                        EnumSet.of(
                            GatewayIntent.GUILD_MESSAGES,
                            GatewayIntent.MESSAGE_CONTENT,
                            GatewayIntent.GUILD_MEMBERS,
                            GatewayIntent.GUILD_MODERATION
                        )
                    )
                    .setMemberCachePolicy(MemberCachePolicy.ALL)
                    .setChunkingFilter(ChunkingFilter.NONE)
                    .addEventListeners(new DiscordGatewayListener(this));

                JDA built = builder.build();
                built.awaitReady();
                this.jda = built;
                registerSlashCommands(built, cfg);
                logger.module("Discord", "bot ready");
            } catch (Exception ex) {
                this.jda = null;
                logger.warn("Discord bot failed to start (fail soft): " + ex.getMessage());
            } finally {
                starting.set(false);
            }
        });
    }

    public void reload(DiscordConfig config) {
        this.config = config;
        this.staffChatWebhooks.clear();
        this.punishments = new DiscordPunishmentHandler(platform, storage, redis, banCheck, logger, language, proxyId);
        start();
    }

    public void stop() {
        JDA current = this.jda;
        this.jda = null;
        if (current == null) return;

        try {
            current.shutdown();
        } catch (Exception ex) {
            logger.warn("Discord bot shutdown: " + ex.getMessage());
        }
    }

    public boolean ready() {
        return jda != null && config != null && config.enabled();
    }

    public void mirrorWebhook(String name, Map<String, String> placeholders) {
        DiscordConfig cfg = config;
        if (!ready() || cfg == null || !cfg.sendWebhookEvents()) return;

        String key = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if ("staff-auth".equals(key)) return;

        if (
            ("donations".equals(key) || "donation".equals(key)) &&
            (!cfg.store().enabled() || !cfg.store().donationsModule())
        ) {
            return;
        }

        String channelKey = switch (key) {
            case "donations", "donation" -> DiscordChannelKey.STORE.id();
            case "status" -> DiscordChannelKey.STATUS.id();
            case "stream", "video", "reports", "request", "maintenance", "blacklist" -> DiscordChannelKey.STATUS.id();
            default -> key;
        };

        WebhookFormat format = webhooks.format(key).orElse(null);
        if (format != null) {
            sendEmbed(channelKey, DiscordEmbeds.fromWebhookFormat(format, placeholders));
            return;
        }

        if (DiscordChannelKey.STORE.id().equals(channelKey) && cfg.store().enabled() && cfg.store().donationsModule()) {
            sendTemplate(channelKey, "store", placeholders);
        }
    }

    public void onGuildMemberJoin(Member member) {
        if (member == null || member.getUser().isBot() || !ready()) return;
        DiscordConfig cfg = config;
        if (cfg == null || !cfg.welcome().enabled()) return;

        var guild = member.getGuild();
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("user", member.getEffectiveName());
        ph.put("mention", member.getAsMention());
        ph.put("guild", guild.getName());
        ph.put("members", String.valueOf(guild.getMemberCount()));
        ph.put("player", member.getEffectiveName());
        sendTemplate(DiscordChannelKey.WELCOME.id(), "welcome", ph);
    }

    public void onGuildMemberRemove(Member member) {
        if (member == null || member.getUser().isBot() || !ready()) return;
        DiscordConfig cfg = config;
        if (cfg == null || !cfg.goodbye().enabled()) return;

        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("user", member.getEffectiveName());
        ph.put("mention", member.getUser().getAsMention());
        ph.put("guild", member.getGuild().getName());
        ph.put("members", String.valueOf(member.getGuild().getMemberCount()));
        ph.put("player", member.getEffectiveName());
        sendTemplate(DiscordChannelKey.GOODBYE.id(), "goodbye", ph);
    }

    public void onStaffChatFromMinecraft(String player, String rank, String server, String message) {
        if (!ready() || message == null || message.isBlank()) return;
        DiscordConfig cfg = config;
        if (cfg == null || !cfg.staffChat().enabled()) return;

        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", player == null ? "?" : player);
        ph.put("rank", rank == null ? "" : rank);
        ph.put("server", server == null ? "?" : server);
        ph.put("message", message);

        String webhookUrl = cfg.staffChat().webhookUrl();
        if (webhookUrl == null || webhookUrl.isBlank()) {
            sendTemplate(DiscordChannelKey.STAFF_CHAT.id(), "staff-chat", ph);
            return;
        }

        String format = cfg.staffChat().format();
        if (format == null || format.isBlank()) format = "**[%server%]** %message%";
        DiscordWebhookExecutor.sendContent(
            platform,
            logger,
            webhookUrl,
            cfg.staffChat().username(),
            cfg.staffChat().avatarUrl(),
            format,
            ph
        );
    }

    public void relayDiscordStaffChat(String discordName, String message) {
        StaffChatService chat = staffChat;
        DiscordConfig cfg = config;
        if (chat == null || cfg == null || !cfg.staffChat().enabled()) return;
        chat.fromDiscord(discordName, message);
    }

    public void emitBoost(String booster, String avatarUrl, int totalBoosts, String guildName) {
        DiscordConfig cfg = config;
        if (cfg == null || !cfg.boost().enabled()) return;

        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("booster", booster == null ? "?" : booster);
        ph.put("player", booster == null ? "?" : booster);
        ph.put("boosts", String.valueOf(totalBoosts));
        ph.put("guild", guildName == null ? "?" : guildName);
        sendTemplate(DiscordChannelKey.BOOST.id(), "boost", ph);
    }

    public String sendStaffRegMessage(us.iorilabs.staffreg.DiscordMessageRequest request, boolean direct) {
        if (!ready() || request == null) return "";

        var embed = us.iorilabs.proxy.staffreg.StaffRegDiscordPort.toJdaEmbed(config, request);
        var buttons = us.iorilabs.proxy.staffreg.StaffRegDiscordPort.toButtons(request);

        if (direct && request.discordUserId() != null && !request.discordUserId().isBlank()) {
            jda.retrieveUserById(request.discordUserId()).queue(
                user ->
                    user.openPrivateChannel().queue(
                        channel -> {
                            var action = channel.sendMessageEmbeds(embed);
                            if (buttons.length > 0) action.setActionRow(buttons);
                            action.queue(null, err -> logger.warn("StaffReg DM failed"));
                        },
                        err -> logger.warn("StaffReg DM open failed")
                    ),
                err -> logger.warn("StaffReg user lookup failed")
            );
            return "queued";
        }

        String channelId = request.channelId();
        if (channelId == null || channelId.isBlank()) {
            channelId = config.channel("staff-auth");
        }
        TextChannel channel = channelId == null || channelId.isBlank() ? null : jda.getTextChannelById(channelId);
        if (channel == null) return "";
        var action = channel.sendMessageEmbeds(embed);
        if (buttons.length > 0) action.setActionRow(buttons);
        action.queue(null, err -> logger.warn("StaffReg channel send failed"));
        return "queued";
    }

    public void sendPunishmentEmbed(DiscordPunishmentHandler.Result result) {
        DiscordConfig cfg = config;
        if (!ready() || cfg == null || !cfg.punishments().enabled()) return;

        DiscordConfig.EmbedTemplate template = cfg.embed("punishment-" + result.type().name());
        if (template.blank()) template = cfg.embed("punishment");
        sendTo(cfg.punishmentChannelId(result.type()), DiscordEmbeds.fromTemplate(template, result.placeholders()));
    }

    public void sendCommandLog(Map<String, String> placeholders) {
        if (ready()) sendTemplate(DiscordChannelKey.COMMAND_LOG.id(), "command-log", placeholders);
    }

    public MessageEmbed embed(String key, Map<String, String> placeholders) {
        return DiscordEmbeds.fromTemplate(config.embed(key), placeholders);
    }

    public MessageEmbed statusEmbed(String serverName) {
        return embed("status", statusPlaceholders(serverName));
    }

    public Guild guild() {
        JDA current = jda;
        DiscordConfig cfg = config;
        if (current == null || cfg == null) return null;
        if (!cfg.guildId().isBlank()) {
            try {
                return current.getGuildById(cfg.guildId());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return current.getGuilds().size() == 1 ? current.getGuilds().get(0) : null;
    }

    public List<String> statusChoices(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (BackendServer s : platform.registeredServers()) {
            String name = s.name();
            if (name == null || name.isBlank()) continue;
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(name);
            if (out.size() >= 25) break;
        }
        return out;
    }

    public void onPlayerJoin(ProxyPlayer player) {
        DiscordLinkService service = links;
        DiscordRoleSync sync = roles;
        if (player == null || service == null || sync == null || !ready()) return;

        platform
            .asyncExecutor()
            .execute(() ->
                service.discordId(player.uuid()).ifPresent(id -> sync.apply(player.uuid(), player.name(), id))
            );
    }

    private Map<String, String> statusPlaceholders(String serverName) {
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("online", String.valueOf(platform.onlinePlayers().size()));
        ph.put("proxy", proxyId);
        ph.put("servers", String.valueOf(platform.registeredServers().size()));
        ph.put(
            "maintenance",
            maintenance != null && maintenance.isGlobalActive()
                ? "Yes"
                : maintenance != null && serverName != null && maintenance.isServerBlocked(serverName)
                  ? "Yes"
                  : "No"
        );
        ph.put("server", serverName == null ? "?" : serverName);

        var srv = serverName == null ? Optional.<BackendServer>empty() : platform.server(serverName);
        if (srv.isEmpty()) {
            ph.put("server_online", "?");
            ph.put("server_players", "?");
            ph.put("ping", "?");
            ph.put("tps", "?");
            return ph;
        }

        BackendServer s = srv.get();
        ph.put("server_online", s.online() ? "Online" : "Offline");
        ph.put("server_players", s.players() + "/?");
        ph.put("ping", "?");
        ph.put("tps", "?");
        return ph;
    }

    private void sendTemplate(String channelKey, String embedKey, Map<String, String> placeholders) {
        if (!ready() || config == null) return;
        MessageEmbed embed = DiscordEmbeds.fromTemplate(config.embed(embedKey), placeholders);
        sendEmbed(channelKey, embed);
    }

    private void sendEmbed(String channelKey, MessageEmbed embed) {
        DiscordConfig cfg = config;
        if (cfg != null) sendTo(cfg.channel(channelKey), embed);
    }

    private void sendTo(String channelId, MessageEmbed embed) {
        JDA current = jda;
        if (current == null || embed == null || channelId == null || channelId.isBlank()) return;

        try {
            TextChannel channel = current.getTextChannelById(channelId);
            if (channel == null) return;
            channel
                .sendMessageEmbeds(embed)
                .queue(null, err -> logger.warn("Discord send failed: " + err.getMessage()));
        } catch (RuntimeException ex) {
            logger.warn("Discord channel " + channelId + " unavailable: " + ex.getMessage());
        }
    }

    private void registerSlashCommands(JDA jda, DiscordConfig cfg) {
        if (!cfg.slashCommands() || router == null) return;

        try {
            Guild guild = guild();
            if (guild == null) {
                logger.warn(
                    "Discord GUILD-ID is empty or the bot is not in that server: slash commands not registered"
                );
                return;
            }
            guild.updateCommands().addCommands(router.definitions(cfg)).queue();
        } catch (Exception ex) {
            logger.warn("Discord slash register failed: " + ex.getMessage());
        }
    }
}
