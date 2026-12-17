package us.iorilabs.proxy.discord.community;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.utils.FileUpload;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordCommunityConfig;
import us.iorilabs.proxy.discord.DiscordEmbeds;

@RequiredArgsConstructor
final class TicketArchive {

    static final int MAX_RATING = 5;

    private static final String NONE = "—";

    private final IoriProxy proxy;
    private final CommunitySql sql;

    boolean save(TextChannel channel, CommunitySql.Ticket ticket) {
        DiscordCommunityConfig.Tickets tickets = config().tickets();
        boolean ask = tickets.rating() && ticket.rating() == 0 && !ticket.ownerId().equals(ticket.closedBy());
        if (tickets.logChannelId().isBlank() && !tickets.transcriptToUser() && !ask) return true;

        MessageEmbed embed = embed(ticket);
        String file = "ticket-" + ticket.id() + ".html";
        byte[] transcript;
        try {
            transcript = TicketTranscript.render(channel, "Ticket #" + ticket.id(), details(channel.getJDA(), ticket));
            if (!tickets.logChannelId().isBlank()) {
                TextChannel log = channel.getGuild().getTextChannelById(tickets.logChannelId());
                if (log == null) throw new IllegalStateException("LOG-CHANNEL-ID not found");
                String messageId = log
                    .sendMessageEmbeds(embed)
                    .addFiles(FileUpload.fromData(transcript, file))
                    .complete()
                    .getId();
                sql.ticketLog(ticket.id(), messageId);
            }
        } catch (RuntimeException | SQLException ex) {
            proxy.logger().warn("Ticket transcript failed, channel kept: " + ex.getMessage());
            return false;
        }
        sendToOwner(channel.getJDA(), ticket, embed, tickets.transcriptToUser() ? transcript : null, file, ask);
        return true;
    }

    void refresh(JDA jda, long ticketId) throws SQLException {
        Optional<CommunitySql.Ticket> ticket = sql.ticket(ticketId);
        if (ticket.isEmpty() || ticket.get().logMessageId() == null) return;

        TextChannel log = jda.getTextChannelById(config().tickets().logChannelId());
        if (log == null) return;
        log.editMessageEmbedsById(ticket.get().logMessageId(), embed(ticket.get())).queue(null, ignored -> {});
    }

    static List<Button> stars(String prefix) {
        List<Button> buttons = new ArrayList<>();
        for (int stars = 1; stars <= MAX_RATING; stars++) buttons.add(Button.secondary(prefix + stars, stars + " ⭐"));
        return buttons;
    }

    private void sendToOwner(
        JDA jda,
        CommunitySql.Ticket ticket,
        MessageEmbed embed,
        byte[] transcript,
        String file,
        boolean ask
    ) {
        if (transcript == null && !ask) return;
        jda.retrieveUserById(ticket.ownerId())
            .flatMap(User::openPrivateChannel)
            .flatMap(dm -> {
                var message = dm.sendMessageEmbeds(embed);
                if (transcript != null) message = message.addFiles(FileUpload.fromData(transcript, file));
                if (ask) {
                    message = message
                        .addContent(config().message("TICKET-RATE", Map.of()))
                        .addActionRow(stars(TicketService.PREFIX + "score:" + ticket.id() + "-"));
                }
                return message;
            })
            .queue(null, ignored -> {});
    }

    private MessageEmbed embed(CommunitySql.Ticket ticket) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("number", String.valueOf(ticket.id()));
        values.put("owner", mention(ticket.ownerId()));
        values.put("category", categoryName(ticket));
        values.put("staff", mention(ticket.claimedBy()));
        values.put("closed_by", mention(ticket.closedBy()));
        values.put("rating", rating(ticket));
        values.put("comment", ticket.comment() == null || ticket.comment().isBlank() ? NONE : ticket.comment());
        return DiscordEmbeds.fromTemplate(config().tickets().closed(), values);
    }

    private Map<String, String> details(JDA jda, CommunitySql.Ticket ticket) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put(config().message("TRANSCRIPT-CATEGORY", Map.of()), categoryName(ticket));
        details.put(config().message("TRANSCRIPT-OWNER", Map.of()), name(jda, ticket.ownerId()));
        details.put(config().message("TRANSCRIPT-STAFF", Map.of()), name(jda, ticket.claimedBy()));
        details.put(config().message("TRANSCRIPT-CLOSED-BY", Map.of()), name(jda, ticket.closedBy()));
        details.put(config().message("TRANSCRIPT-RATING", Map.of()), rating(ticket));
        if (ticket.comment() != null && !ticket.comment().isBlank()) {
            details.put(config().message("TRANSCRIPT-COMMENT", Map.of()), ticket.comment());
        }
        return details;
    }

    private String categoryName(CommunitySql.Ticket ticket) {
        DiscordCommunityConfig.Category category = config().tickets().categories().get(ticket.category());
        return category == null ? ticket.category() : category.name();
    }

    private String rating(CommunitySql.Ticket ticket) {
        if (ticket.rating() <= 0) return config().message("RATING-NONE", Map.of());
        return "⭐".repeat(ticket.rating()) + " (" + ticket.rating() + "/" + MAX_RATING + ")";
    }

    private static String name(JDA jda, String id) {
        if (id == null) return NONE;
        try {
            return jda.retrieveUserById(id).complete().getName();
        } catch (RuntimeException ex) {
            return id;
        }
    }

    private static String mention(String id) {
        return id == null ? NONE : "<@" + id + ">";
    }

    private DiscordCommunityConfig config() {
        return proxy.configs().community();
    }
}
