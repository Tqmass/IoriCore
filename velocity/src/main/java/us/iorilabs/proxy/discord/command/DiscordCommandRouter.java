package us.iorilabs.proxy.discord.command;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.Channel;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.DiscordBotService;
import us.iorilabs.proxy.discord.DiscordPunishmentHandler;
import us.iorilabs.proxy.discord.community.TicketService;
import us.iorilabs.proxy.discord.enums.DiscordAccess;
import us.iorilabs.proxy.discord.enums.DiscordCommandKey;
import us.iorilabs.proxy.discord.enums.DiscordPunishmentType;
import us.iorilabs.proxy.discord.link.DiscordLinkService;
import us.iorilabs.proxy.discord.link.DiscordRoleSync;
import us.iorilabs.proxy.platform.BackendServer;
import us.iorilabs.proxy.player.PlayerPresence;
import us.iorilabs.proxy.player.ProfileLookup;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.utilities.DurationParser;

public final class DiscordCommandRouter {

    private static final int MAX_CHOICES = 25;
    private static final int MAX_ANNOUNCE = 256;
    private static final int MAX_COMMAND = 200;
    private static final int MAX_SERVER_LINES = 3_500;
    private static final String STAFF_PERMISSION = "ioriproxy.staff";
    private static final String NONE = "—";
    private static final String CHANNEL = "#channel";
    private static final String ACTION = "#action";
    private static final Set<DiscordCommandKey> SLASH_ONLY = EnumSet.of(
        DiscordCommandKey.LINK,
        DiscordCommandKey.TICKET,
        DiscordCommandKey.TICKET_PANEL,
        DiscordCommandKey.GIVEAWAY
    );

    private final IoriProxy proxy;
    private final DiscordBotService bot;
    private final DiscordRoleSync roles;
    private final ProfileLookup lookup;

    public DiscordCommandRouter(IoriProxy proxy, DiscordBotService bot, DiscordRoleSync roles) {
        this.proxy = proxy;
        this.bot = bot;
        this.roles = roles;
        this.lookup = new ProfileLookup(proxy.storage(), proxy.logger());
    }

    public List<CommandData> definitions(DiscordConfig config) {
        List<CommandData> out = new ArrayList<>();
        for (DiscordCommandKey key : DiscordCommandKey.values()) {
            DiscordConfig.CommandRule rule = config.command(key);
            if (rule.access() == DiscordAccess.DISABLED || !available(key)) continue;

            SlashCommandData data = Commands.slash(key.id(), rule.description()).setGuildOnly(true);
            switch (key) {
                case LINK -> data.addOption(OptionType.STRING, "code", "Minecraft: /sync", true);
                case PROFILE -> data.addOption(OptionType.STRING, "player", "Minecraft", false, true);
                case STATUS -> data.addOption(OptionType.STRING, "server", "Server", true, true);
                case FIND, HISTORY, UNBAN, UNMUTE, UNWARN -> data.addOption(
                    OptionType.STRING,
                    "player",
                    "Minecraft",
                    true,
                    true
                );
                case BAN, MUTE, WARN, KICK -> {
                    data.addOption(OptionType.STRING, "player", "Minecraft", true, true);
                    data.addOption(OptionType.STRING, "reason", "Reason", true);
                }
                case TEMPBAN, TEMPMUTE -> {
                    data.addOption(OptionType.STRING, "player", "Minecraft", true, true);
                    data.addOption(OptionType.STRING, "duration", "30m, 12h, 7d", true);
                    data.addOption(OptionType.STRING, "reason", "Reason", true);
                }
                case GIVEAWAY -> data.addSubcommands(
                    new SubcommandData("start", rule.description())
                        .addOption(OptionType.STRING, "duration", "30m, 12h, 7d", true)
                        .addOption(OptionType.INTEGER, "winners", "1-20", true)
                        .addOption(OptionType.STRING, "prize", "Prize", true),
                    new SubcommandData("end", rule.description()).addOption(OptionType.STRING, "id", "ID", true),
                    new SubcommandData("reroll", rule.description()).addOption(OptionType.STRING, "id", "ID", true)
                );
                case TICKET -> data.addSubcommands(TicketService.subcommands(proxy.configs().community()));
                case ANNOUNCE -> data.addOption(OptionType.STRING, "message", "Message", true);
                case EXECUTE -> {
                    data.addOption(OptionType.STRING, "server", "Server", true, true);
                    data.addOption(OptionType.STRING, "command", "Command", true);
                }
                default -> {
                }
            }
            out.add(data);
        }
        return out;
    }

    public void onSlash(SlashCommandInteractionEvent event) {
        DiscordConfig config = bot.config();
        DiscordCommandKey key = DiscordCommandKey.fromId(event.getName());
        if (config == null || !config.slashCommands() || key == null) return;

        Optional<String> denied = denied(config, key, event.getMember(), event.getChannel());
        if (denied.isPresent()) {
            event.reply(denied.get()).setEphemeral(true).queue();
            return;
        }

        if (key == DiscordCommandKey.TICKET) {
            bot.tickets().onSlash(event);
            return;
        }

        Map<String, String> args = new LinkedHashMap<>();
        for (OptionMapping option : event.getOptions()) {
            args.put(option.getName(), option.getAsString());
        }
        args.put(CHANNEL, event.getChannelId());
        if (event.getSubcommandName() != null) args.put(ACTION, event.getSubcommandName());
        event.deferReply(true).queue();
        run(key, event.getUser(), event.getMember(), args, reply -> {
            if (reply.embed() != null) event.getHook().sendMessageEmbeds(reply.embed()).queue();
            else event.getHook().sendMessage(reply.text()).queue();
        });
    }

    public void onPrefix(MessageReceivedEvent event) {
        DiscordConfig config = bot.config();
        if (config == null || !config.prefixCommands() || config.prefix().isBlank()) return;

        String raw = event.getMessage().getContentRaw();
        if (!raw.startsWith(config.prefix())) return;

        String[] parts = raw.substring(config.prefix().length()).trim().split("\\s+");
        DiscordCommandKey key = DiscordCommandKey.fromId(parts[0]);
        if (key == null || SLASH_ONLY.contains(key) || !available(key)) return;

        Optional<String> denied = denied(config, key, event.getMember(), event.getChannel());
        if (denied.isPresent()) {
            event.getChannel().sendMessage(denied.get()).queue();
            return;
        }
        run(key, event.getAuthor(), event.getMember(), prefixArgs(key, parts), reply -> {
            if (reply.embed() != null) event.getChannel().sendMessageEmbeds(reply.embed()).queue();
            else event.getChannel().sendMessage(reply.text()).queue();
        });
    }

    public void onAutoComplete(CommandAutoCompleteInteractionEvent event) {
        DiscordConfig config = bot.config();
        DiscordCommandKey key = DiscordCommandKey.fromId(event.getName());
        if (config == null || key == null) return;

        String query = event.getFocusedOption().getValue().toLowerCase(Locale.ROOT);
        String option = event.getFocusedOption().getName();
        List<String> choices = List.of();
        if (
            "server".equals(option) &&
            DiscordAccessPolicy.allows(config, event.getMember(), config.command(key).access())
        ) {
            choices = bot.statusChoices(query);
        } else if ("player".equals(option) && DiscordAccessPolicy.staff(config, event.getMember())) {
            choices = players(query);
        }
        event.replyChoiceStrings(choices).queue();
    }

    private void run(DiscordCommandKey key, User user, Member member, Map<String, String> args, Consumer<Reply> sink) {
        proxy
            .platform()
            .asyncExecutor()
            .execute(() -> {
                Reply reply;
                try {
                    reply = handle(key, user, member, args);
                } catch (RuntimeException ex) {
                    proxy.logger().error("Discord command /" + key.id() + " failed", ex);
                    reply = text("ERROR", Map.of());
                }
                sink.accept(reply);
            });
    }

    private Reply handle(DiscordCommandKey key, User user, Member member, Map<String, String> args) {
        return switch (key) {
            case LINK -> link(user, args.get("code"));
            case UNLINK -> unlink(user);
            case PROFILE -> profile(user, member, args.get("player"));
            case ONLINE -> online();
            case STATUS -> Reply.of(bot.statusEmbed(args.get("server")));
            case FIND -> find(args.get("player"));
            case HISTORY -> history(args.get("player"));
            case TICKET_PANEL -> new Reply(bot.tickets().publishPanel(args.get(CHANNEL)), null);
            case GIVEAWAY -> new Reply(giveaway(user, args), null);
            case BAN, TEMPBAN, MUTE, TEMPMUTE, WARN, KICK -> punish(key, user, member, args);
            case UNBAN, UNMUTE, UNWARN -> revoke(key, user, args.get("player"));
            case ANNOUNCE -> announce(user, args.get("message"));
            case EXECUTE -> execute(user, args.get("server"), args.get("command"));
            case TICKET -> text("COMMAND-DISABLED", Map.of());
        };
    }

    private Reply link(User user, String code) {
        DiscordLinkService links = proxy.discordLinks();
        if (links == null) return text("LINK-UNAVAILABLE", Map.of());

        DiscordLinkService.Redeem result = links.redeem(code, user.getId());
        return switch (result.result()) {
            case LINKED -> {
                roles.apply(result.uuid(), result.name(), user.getId());
                yield text("LINK-OK", Map.of("player", result.name()));
            }
            case INVALID_CODE -> text("LINK-INVALID", Map.of());
            case RATE_LIMITED -> text("LINK-RATE", Map.of());
            case UNAVAILABLE -> text("LINK-UNAVAILABLE", Map.of());
        };
    }

    private Reply unlink(User user) {
        DiscordLinkService links = proxy.discordLinks();
        if (links == null || !links.available()) return text("LINK-UNAVAILABLE", Map.of());

        Optional<UUID> uuid = links.uuidByDiscord(user.getId());
        if (uuid.isEmpty()) return text("NOT-LINKED", Map.of());
        if (!links.unlinkNow(uuid.get())) return text("LINK-UNAVAILABLE", Map.of());
        return text("UNLINK-OK", Map.of());
    }

    private Reply profile(User user, Member member, String player) {
        Optional<UUID> linked =
            proxy.discordLinks() == null ? Optional.empty() : proxy.discordLinks().uuidByDiscord(user.getId());
        UUID uuid;
        String name;
        if (player == null || player.isBlank()) {
            if (linked.isEmpty()) return text("NOT-LINKED", Map.of());
            uuid = linked.get();
            name = lookup.nameOf(uuid).orElse("?");
        } else {
            Optional<ProfileLookup.Known> known = resolve(player);
            if (known.isEmpty()) return text("PLAYER-NOT-FOUND", Map.of("player", safe(player)));
            uuid = known.get().uuid();
            name = known.get().name();
        }

        boolean mayLocate = DiscordAccessPolicy.staff(bot.config(), member) || linked.filter(uuid::equals).isPresent();
        int friends = lookup.friendCount(uuid);

        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", name);
        placeholders.put("rank", rank(uuid));
        placeholders.put("status", mayLocate ? status(uuid) : NONE);
        placeholders.put(
            "first_join",
            date(proxy.playerData() == null ? 0L : proxy.playerData().firstJoinMillis(uuid))
        );
        placeholders.put("last_join", date(proxy.playerData() == null ? 0L : proxy.playerData().lastJoinMillis(uuid)));
        placeholders.put(
            "playtime",
            proxy.playtime() == null ? NONE : DurationParser.format(proxy.playtime().totalMillis(uuid))
        );
        placeholders.put("friends", friends < 0 ? NONE : String.valueOf(friends));
        placeholders.put("discord", mention(uuid));
        return Reply.of(bot.embed("profile", placeholders));
    }

    private Reply online() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (BackendServer server : proxy.platform().registeredServers()) counts.put(server.name(), 0);

        int total = 0;
        for (PlayerPresence presence : proxy.presence().all()) {
            total++;
            if (presence.server() != null && !presence.server().isBlank()) {
                counts.merge(presence.server(), 1, Integer::sum);
            }
        }

        StringBuilder lines = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            Map<String, String> row = Map.of("server", entry.getKey(), "count", String.valueOf(entry.getValue()));
            String line = bot.config().reply("ONLINE-LINE", row);
            if (lines.length() + line.length() > MAX_SERVER_LINES) break;
            lines.append(line).append('\n');
        }
        return Reply.of(
            bot.embed("online", Map.of("online", String.valueOf(total), "servers", lines.toString().trim()))
        );
    }

    private Reply find(String player) {
        if (player == null || player.isBlank()) return text("PLAYER-NOT-FOUND", Map.of("player", "?"));
        return proxy
            .presence()
            .findByName(player.trim())
            .map(found -> text("FIND-OK", Map.of("player", found.name(), "server", found.server())))
            .orElseGet(() -> text("FIND-OFFLINE", Map.of("player", safe(player))));
    }

    private Reply history(String player) {
        Optional<ProfileLookup.Known> target = resolve(player);
        if (target.isEmpty()) return text("PLAYER-NOT-FOUND", Map.of("player", safe(player)));

        Optional<List<DiscordPunishmentHandler.Entry>> entries = bot.punishments().history(target.get().uuid());
        if (entries.isEmpty()) return text("PUNISH-UNAVAILABLE", Map.of());
        if (entries.get().isEmpty()) return text("HISTORY-EMPTY", Map.of("player", target.get().name()));

        StringBuilder lines = new StringBuilder();
        for (DiscordPunishmentHandler.Entry entry : entries.get()) {
            String state = entry.revoked() ? "HISTORY-REVOKED" : entry.active() ? "HISTORY-ACTIVE" : "HISTORY-EXPIRED";
            Map<String, String> row = new LinkedHashMap<>();
            row.put("id", String.valueOf(entry.id()));
            row.put("type", entry.type());
            row.put("actor", entry.actor());
            row.put("date", date(entry.createdAt()));
            row.put("status", bot.config().reply(state, Map.of("actor", entry.revokedBy())));
            row.put("reason", entry.reason());
            String line = bot.config().reply("HISTORY-LINE", row);
            if (lines.length() + line.length() > MAX_SERVER_LINES) break;
            lines.append(line).append('\n');
        }
        return Reply.of(
            bot.embed("history", Map.of("player", target.get().name(), "entries", lines.toString().trim()))
        );
    }

    private String giveaway(User user, Map<String, String> args) {
        String action = args.getOrDefault(ACTION, "");
        return switch (action) {
            case "start" -> bot.giveaways().create(
                args.get(CHANNEL),
                user.getId(),
                args.get("duration"),
                args.get("winners"),
                args.get("prize")
            );
            case "end" -> bot.giveaways().end(args.get("id"));
            default -> bot.giveaways().reroll(args.get("id"));
        };
    }

    private Reply punish(DiscordCommandKey key, User user, Member member, Map<String, String> args) {
        Optional<ProfileLookup.Known> target = resolve(args.get("player"));
        if (target.isEmpty()) return text("PLAYER-NOT-FOUND", Map.of("player", safe(args.get("player"))));
        if (protectedTarget(member, target.get().uuid())) {
            return text("TARGET-PROTECTED", Map.of("player", target.get().name()));
        }

        DiscordPunishmentHandler.Result result = bot
            .punishments()
            .apply(
                DiscordPunishmentType.fromName(key.name()),
                target.get(),
                args.get("duration"),
                args.get("reason"),
                user.getName()
            );
        if (!result.success()) return text(result.error(), Map.of());

        bot.sendPunishmentEmbed(result);
        return text("PUNISH-OK", result.placeholders());
    }

    private Reply revoke(DiscordCommandKey key, User user, String player) {
        Optional<ProfileLookup.Known> target = resolve(player);
        if (target.isEmpty()) return text("PLAYER-NOT-FOUND", Map.of("player", safe(player)));

        int revoked = bot.punishments().revoke(target.get(), revokedType(key), user.getName());
        if (revoked < 0) return text("PUNISH-UNAVAILABLE", Map.of());
        if (revoked == 0) return text("REVOKE-NONE", Map.of("player", target.get().name()));

        if (proxy.banCheck() != null) proxy.banCheck().invalidate(target.get().uuid());
        if (proxy.muteCheck() != null) proxy.muteCheck().invalidate(target.get().uuid());
        audit(user, "/" + key.id() + " " + target.get().name());
        return text("REVOKE-OK", Map.of("player", target.get().name(), "actor", user.getName()));
    }

    private static String revokedType(DiscordCommandKey key) {
        return switch (key) {
            case UNBAN -> "BAN";
            case UNMUTE -> "MUTE";
            default -> "WARN";
        };
    }

    private Reply announce(User user, String message) {
        String clean = message == null ? "" : message.replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) return text("ANNOUNCE-EMPTY", Map.of());
        if (clean.length() > MAX_ANNOUNCE) clean = clean.substring(0, MAX_ANNOUNCE);

        proxy.broadcasts().announce(clean);
        audit(user, "/announce " + clean);
        return text("ANNOUNCE-OK", Map.of());
    }

    private Reply execute(User user, String server, String rawCommand) {
        if (!proxy.redis().secured()) return text("EXECUTE-INSECURE", Map.of());

        String command = rawCommand == null ? "" : rawCommand.trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        if (command.isEmpty() || command.length() > MAX_COMMAND || command.chars().anyMatch(Character::isISOControl)) {
            return text("EXECUTE-INVALID", Map.of());
        }

        String label = command.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (!bot.config().executeAllowed().contains(label)) {
            audit(user, "DENIED /execute " + safe(server) + " " + command);
            return text("EXECUTE-NOT-ALLOWED", Map.of("command", safe(label)));
        }

        Optional<BackendServer> target = server == null ? Optional.empty() : proxy.platform().server(server);
        if (target.isEmpty()) return text("SERVER-NOT-FOUND", Map.of("server", safe(server)));

        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.SERVER, target.get().name());
        data.addProperty(NetworkEventKeys.COMMAND, command);
        data.addProperty(NetworkEventKeys.ACTOR, user.getName());
        proxy.redis().publish(new RedisEvent(ProxyEventType.COMMAND_EXECUTE.id(), proxy.redis().proxyId(), data));
        audit(user, "/execute " + target.get().name() + " " + command);
        return text("EXECUTE-OK", Map.of("server", target.get().name(), "command", command.replace("`", "'")));
    }

    private void audit(User user, String action) {
        proxy.logger().module("Discord", user.getName() + " (" + user.getId() + ") " + action);
        bot.sendCommandLog(
            Map.of("actor", user.getName(), "mention", user.getAsMention(), "action", action.replace("`", "'"))
        );
    }

    private boolean protectedTarget(Member actor, UUID target) {
        DiscordConfig config = bot.config();
        if (DiscordAccessPolicy.admin(config, actor)) return false;

        boolean onlineStaff = proxy
            .platform()
            .findPlayerByUuid(target)
            .filter(online -> online.hasPermission(STAFF_PERMISSION))
            .isPresent();
        if (onlineStaff) return true;
        if (proxy.discordLinks() == null || actor == null) return false;

        return proxy
            .discordLinks()
            .discordId(target)
            .map(id -> actor.getGuild().getMemberById(id))
            .filter(linked -> DiscordAccessPolicy.staff(config, linked))
            .isPresent();
    }

    private Optional<ProfileLookup.Known> resolve(String player) {
        if (player == null || player.isBlank()) return Optional.empty();
        String name = player.trim();
        return proxy
            .presence()
            .findByName(name)
            .map(found -> new ProfileLookup.Known(found.uuid(), found.name()))
            .or(() -> lookup.findByName(name));
    }

    private String status(UUID uuid) {
        return proxy
            .presence()
            .findByUuid(uuid)
            .map(found -> bot.config().reply("STATUS-ONLINE", Map.of("server", found.server())))
            .orElseGet(() -> bot.config().reply("STATUS-OFFLINE", Map.of()));
    }

    private String mention(UUID uuid) {
        if (proxy.discordLinks() == null) return NONE;
        return proxy
            .discordLinks()
            .discordId(uuid)
            .map(id -> "<@" + id + ">")
            .orElse(NONE);
    }

    private String rank(UUID uuid) {
        String prefix = proxy.luckPerms() == null ? "" : proxy.luckPerms().getPrefix(uuid);
        String clean = prefix.replaceAll("(?i)[&§](#[0-9a-f]{6}|[0-9a-fk-orx])", "").replaceAll("<[^>]+>", "").trim();
        return clean.isEmpty() ? NONE : clean;
    }

    private Optional<String> denied(DiscordConfig config, DiscordCommandKey key, Member member, Channel channel) {
        DiscordAccess access = config.command(key).access();
        if (access == DiscordAccess.DISABLED) return Optional.of(config.reply("COMMAND-DISABLED", Map.of()));
        if (!DiscordAccessPolicy.allows(config, member, access)) {
            return Optional.of(config.reply("NO-ACCESS", Map.of()));
        }

        List<String> allowed = config.allowedChannels(key);
        if (access != DiscordAccess.EVERYONE && !DiscordAccessPolicy.inChannel(channel, allowed)) {
            String channels = allowed
                .stream()
                .map(id -> "<#" + id + ">")
                .collect(Collectors.joining(", "));
            return Optional.of(config.reply("WRONG-CHANNEL", Map.of("channel", channels)));
        }
        return Optional.empty();
    }

    private boolean available(DiscordCommandKey key) {
        return switch (key) {
            case LINK, UNLINK -> proxy.discordLinks() != null;
            case TICKET, TICKET_PANEL -> bot.tickets() != null && proxy.configs().community().tickets().enabled();
            case GIVEAWAY -> bot.giveaways() != null && proxy.configs().community().giveaways().enabled();
            case BAN, TEMPBAN, UNBAN, MUTE, TEMPMUTE, UNMUTE, WARN, UNWARN, KICK, HISTORY -> proxy
                .configs()
                .settings()
                .moduleEnabled("punishments");
            default -> true;
        };
    }

    private List<String> players(String query) {
        return proxy
            .presence()
            .all()
            .stream()
            .map(PlayerPresence::name)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(query))
            .sorted()
            .limit(MAX_CHOICES)
            .toList();
    }

    private Reply text(String key, Map<String, String> placeholders) {
        return new Reply(bot.config().reply(key, placeholders), null);
    }

    private static Map<String, String> prefixArgs(DiscordCommandKey key, String[] parts) {
        List<String> names = switch (key) {
            case PROFILE, FIND, HISTORY, UNBAN, UNMUTE, UNWARN -> List.of("player");
            case STATUS -> List.of("server");
            case BAN, MUTE, WARN, KICK -> List.of("player", "reason");
            case TEMPBAN, TEMPMUTE -> List.of("player", "duration", "reason");
            case ANNOUNCE -> List.of("message");
            case EXECUTE -> List.of("server", "command");
            default -> List.<String>of();
        };

        Map<String, String> args = new LinkedHashMap<>();
        for (int i = 0; i < names.size() && i + 1 < parts.length; i++) {
            boolean last = i == names.size() - 1;
            String value = last ? String.join(" ", Arrays.copyOfRange(parts, i + 1, parts.length)) : parts[i + 1];
            args.put(names.get(i), value);
        }
        return args;
    }

    private static String date(long millis) {
        return millis <= 0L ? NONE : "<t:" + millis / 1000L + ":f>";
    }

    private static String safe(String value) {
        if (value == null || value.isBlank()) return "?";
        String clean = value.replaceAll("[`*_~|@<>\\p{Cntrl}]", "");
        return clean.length() > 32 ? clean.substring(0, 32) : clean;
    }

    private record Reply(String text, MessageEmbed embed) {
        static Reply of(MessageEmbed embed) {
            return new Reply("", embed);
        }
    }
}
