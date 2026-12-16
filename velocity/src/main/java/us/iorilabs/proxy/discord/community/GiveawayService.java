package us.iorilabs.proxy.discord.community;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.requests.ErrorResponse;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordCommunityConfig;
import us.iorilabs.proxy.discord.DiscordBotService;
import us.iorilabs.proxy.discord.DiscordEmbeds;
import us.iorilabs.proxy.utilities.DurationParser;

@RequiredArgsConstructor
public final class GiveawayService {

    public static final String PREFIX = "giveaway:";

    private static final String TASK = "ioriproxy-giveaways";
    private static final long PERIOD_MILLIS = 15_000L;
    private static final long MIN_DURATION = 60_000L;
    private static final long MAX_DURATION = 60L * 86_400_000L;
    private static final int MAX_WINNERS = 20;
    private static final int MAX_PRIZE = 200;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final IoriProxy proxy;
    private final DiscordBotService bot;
    private final CommunitySql sql;
    private final Set<Long> changed = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean ticking = new AtomicBoolean();

    public void start() {
        stop();
        proxy
            .platform()
            .runTimer(() -> proxy.platform().asyncExecutor().execute(this::tick), PERIOD_MILLIS, PERIOD_MILLIS, TASK);
    }

    public void stop() {
        proxy.platform().cancelTask(TASK);
    }

    public String create(String channelId, String hostId, String duration, String winnersRaw, String prizeRaw) {
        if (!config().giveaways().enabled()) return message("GIVEAWAYS-DISABLED");
        if (!sql.available()) return message("UNAVAILABLE");

        long millis;
        int winners;
        try {
            millis = DurationParser.parseMillis(duration);
            winners = Integer.parseInt(winnersRaw);
        } catch (RuntimeException ex) {
            return message("GIVEAWAY-INVALID");
        }
        String prize = prizeRaw == null ? "" : prizeRaw.trim();
        boolean validTime = millis >= MIN_DURATION && millis <= MAX_DURATION;
        boolean validWinners = winners >= 1 && winners <= MAX_WINNERS;
        if (!validTime || !validWinners || prize.isEmpty() || prize.length() > MAX_PRIZE) {
            return message("GIVEAWAY-INVALID");
        }

        TextChannel channel = channel(channelId);
        if (channel == null) return message("WRONG-CHANNEL");

        long id = 0L;
        try {
            id = sql.createGiveaway(channelId, prize, winners, hostId, System.currentTimeMillis() + millis);
            CommunitySql.Giveaway giveaway = sql.giveaway(id).orElseThrow();
            Message sent = channel
                .sendMessageEmbeds(activeEmbed(giveaway, 0))
                .addActionRow(Button.success(PREFIX + id, message("BUTTON-JOIN")))
                .complete();
            sql.giveawayMessage(id, sent.getId());
            return config().message("GIVEAWAY-CREATED", Map.of("id", String.valueOf(id)));
        } catch (SQLException | RuntimeException ex) {
            proxy.logger().warn("Giveaway create failed: " + ex.getMessage());
            cancel(id);
            return message("UNAVAILABLE");
        }
    }

    public String end(String rawId) {
        try {
            Optional<CommunitySql.Giveaway> found = find(rawId);
            if (found.isEmpty() || !finish(found.get())) return message("GIVEAWAY-NOT-FOUND");
            return message("GIVEAWAY-ENDED");
        } catch (SQLException ex) {
            return failed(ex);
        }
    }

    public String reroll(String rawId) {
        try {
            Optional<CommunitySql.Giveaway> found = find(rawId);
            if (found.isEmpty() || !found.get().ended()) return message("GIVEAWAY-NOT-FOUND");

            TextChannel channel = channel(found.get().channelId());
            if (channel == null) return message("WRONG-CHANNEL");

            List<String> winners = draw(found.get(), channel, 1);
            if (winners.isEmpty()) return message("GIVEAWAY-NO-ENTRIES");
            announce(channel, found.get(), winners, "GIVEAWAY-REROLL");
            return message("GIVEAWAY-REROLLED");
        } catch (SQLException ex) {
            return failed(ex);
        }
    }

    public void onButton(ButtonInteractionEvent event) {
        event.deferReply(true).queue();
        proxy
            .platform()
            .asyncExecutor()
            .execute(() -> {
                String reply;
                try {
                    reply = join(event.getComponentId().substring(PREFIX.length()), event.getMember());
                } catch (SQLException ex) {
                    reply = failed(ex);
                }
                event.getHook().sendMessage(reply).queue();
            });
    }

    private String join(String rawId, Member member) throws SQLException {
        Optional<CommunitySql.Giveaway> found = find(rawId);
        if (member == null || found.isEmpty() || !found.get().active()) return message("GIVEAWAY-OVER");
        if (found.get().endsAt() <= System.currentTimeMillis()) return message("GIVEAWAY-OVER");

        DiscordCommunityConfig.Giveaways rules = config().giveaways();
        boolean linked = proxy.discordLinks() != null && proxy.discordLinks().uuidByDiscord(member.getId()).isPresent();
        if (rules.requireLinked() && !linked) return message("NOT-LINKED");

        boolean hasRole = member
            .getRoles()
            .stream()
            .anyMatch(role -> rules.requiredRoleIds().contains(role.getId()));
        if (!rules.requiredRoleIds().isEmpty() && !hasRole) return message("GIVEAWAY-ROLE");

        long id = found.get().id();
        boolean joined = sql.enter(id, member.getId());
        if (!joined) sql.leave(id, member.getId());
        changed.add(id);
        return message(joined ? "GIVEAWAY-JOINED" : "GIVEAWAY-LEFT");
    }

    private void tick() {
        if (!bot.ready() || !sql.available() || !ticking.compareAndSet(false, true)) return;
        try {
            for (CommunitySql.Giveaway due : sql.dueGiveaways(System.currentTimeMillis())) finish(due);
            for (Long id : List.copyOf(changed)) {
                changed.remove(id);
                Optional<CommunitySql.Giveaway> giveaway = sql.giveaway(id).filter(CommunitySql.Giveaway::active);
                if (giveaway.isPresent()) edit(giveaway.get(), activeEmbed(giveaway.get(), sql.entries(id)), false);
            }
        } catch (SQLException | RuntimeException ex) {
            proxy.logger().warn("Giveaway update failed: " + ex.getMessage());
        } finally {
            ticking.set(false);
        }
    }

    private boolean finish(CommunitySql.Giveaway giveaway) throws SQLException {
        if (!sql.finishGiveaway(giveaway.id(), "ENDED")) return false;

        TextChannel channel = channel(giveaway.channelId());
        if (channel == null) {
            proxy.logger().warn("Giveaway #" + giveaway.id() + " ended but its channel no longer exists");
            return true;
        }
        List<String> winners = draw(giveaway, channel, giveaway.winners());
        Map<String, String> placeholders = placeholders(giveaway, sql.entries(giveaway.id()));
        placeholders.put("winners", winners.isEmpty() ? message("GIVEAWAY-NOBODY") : mentions(winners));
        edit(giveaway, DiscordEmbeds.fromTemplate(config().giveaways().ended(), placeholders), true);
        if (!winners.isEmpty()) announce(channel, giveaway, winners, "GIVEAWAY-WINNERS");
        return true;
    }

    private List<String> draw(CommunitySql.Giveaway giveaway, TextChannel channel, int amount) throws SQLException {
        List<String> candidates = new ArrayList<>(sql.candidates(giveaway.id()));
        Collections.shuffle(candidates, RANDOM);
        List<String> winners = new ArrayList<>();
        for (String candidate : candidates) {
            if (winners.size() >= amount) break;
            if (!inGuild(channel, candidate)) continue;
            sql.won(giveaway.id(), candidate);
            winners.add(candidate);
        }
        return winners;
    }

    private static boolean inGuild(TextChannel channel, String userId) {
        try {
            channel.getGuild().retrieveMemberById(userId).complete();
            return true;
        } catch (ErrorResponseException ex) {
            ErrorResponse error = ex.getErrorResponse();
            return error != ErrorResponse.UNKNOWN_MEMBER && error != ErrorResponse.UNKNOWN_USER;
        }
    }

    private void announce(TextChannel channel, CommunitySql.Giveaway giveaway, List<String> winners, String key) {
        channel
            .sendMessage(config().message(key, Map.of("winners", mentions(winners), "prize", giveaway.prize())))
            .setAllowedMentions(Set.of(Message.MentionType.USER))
            .queue(null, err -> proxy.logger().warn("Giveaway announce failed: " + err.getMessage()));
    }

    private void edit(CommunitySql.Giveaway giveaway, MessageEmbed embed, boolean over) {
        TextChannel channel = channel(giveaway.channelId());
        if (channel == null || giveaway.messageId() == null) return;

        var action = channel.editMessageEmbedsById(giveaway.messageId(), embed);
        if (over) action = action.setComponents();
        action.queue(null, err -> proxy.logger().warn("Giveaway message update failed: " + err.getMessage()));
    }

    private MessageEmbed activeEmbed(CommunitySql.Giveaway giveaway, int entries) {
        return DiscordEmbeds.fromTemplate(config().giveaways().active(), placeholders(giveaway, entries));
    }

    private static Map<String, String> placeholders(CommunitySql.Giveaway giveaway, int entries) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("id", String.valueOf(giveaway.id()));
        out.put("prize", giveaway.prize());
        out.put("amount", String.valueOf(giveaway.winners()));
        out.put("host", "<@" + giveaway.hostId() + ">");
        out.put("ends", "<t:" + giveaway.endsAt() / 1000L + ":R>");
        out.put("entries", String.valueOf(entries));
        return out;
    }

    private Optional<CommunitySql.Giveaway> find(String rawId) throws SQLException {
        if (rawId == null) return Optional.empty();
        try {
            return sql.giveaway(Long.parseLong(rawId.replace("#", "").trim()));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private void cancel(long id) {
        if (id <= 0L) return;
        try {
            sql.finishGiveaway(id, "CANCELLED");
        } catch (SQLException ex) {
            proxy.logger().warn("Giveaway #" + id + " could not be cancelled: " + ex.getMessage());
        }
    }

    private TextChannel channel(String id) {
        return bot.jda() == null || id == null ? null : bot.jda().getTextChannelById(id);
    }

    private DiscordCommunityConfig config() {
        return proxy.configs().community();
    }

    private String failed(SQLException ex) {
        proxy.logger().warn("Giveaway query failed: " + ex.getMessage());
        return message("UNAVAILABLE");
    }

    private String message(String key) {
        return config().message(key, Map.of());
    }

    private static String mentions(List<String> ids) {
        return ids
            .stream()
            .map(id -> "<@" + id + ">")
            .collect(Collectors.joining(", "));
    }
}
