package us.iorilabs.proxy.discord.community;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import net.dv8tion.jda.api.utils.FileUpload;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordCommunityConfig;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.DiscordBotService;
import us.iorilabs.proxy.discord.DiscordEmbeds;
import us.iorilabs.proxy.discord.command.DiscordAccessPolicy;
import us.iorilabs.proxy.player.ProfileLookup;

@RequiredArgsConstructor
public final class TicketService {

    public static final String PREFIX = "ticket:";

    private static final String MODAL = PREFIX + "modal:";
    private static final int TRANSCRIPT_MESSAGES = 1_000;
    private static final int MAX_LABEL = 45;
    private static final int MAX_TEXT = 100;
    private static final String NONE = "—";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final EnumSet<Permission> ACCESS = EnumSet.of(
        Permission.VIEW_CHANNEL,
        Permission.MESSAGE_SEND,
        Permission.MESSAGE_HISTORY,
        Permission.MESSAGE_ATTACH_FILES,
        Permission.MESSAGE_EMBED_LINKS
    );

    private final IoriProxy proxy;
    private final DiscordBotService bot;
    private final CommunitySql sql;
    private final Set<String> opening = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> lastOpened = new ConcurrentHashMap<>();

    public String publishPanel(String channelId) {
        DiscordCommunityConfig.Tickets tickets = config().tickets();
        if (!tickets.enabled() || tickets.categories().isEmpty()) return message("TICKETS-DISABLED");
        if (!sql.available()) return message("UNAVAILABLE");

        TextChannel channel = bot.jda() == null ? null : bot.jda().getTextChannelById(channelId);
        if (channel == null) return message("WRONG-CHANNEL");

        StringSelectMenu.Builder menu = StringSelectMenu.create(PREFIX + "open").setPlaceholder(
            cut(message("TICKET-SELECT"), MAX_TEXT)
        );
        for (DiscordCommunityConfig.Category category : tickets.categories().values()) {
            menu.addOption(
                cut(category.name(), MAX_TEXT),
                category.id(),
                category.description().isBlank() ? null : cut(category.description(), MAX_TEXT),
                category.emoji().isBlank() ? null : Emoji.fromFormatted(category.emoji())
            );
        }
        channel
            .sendMessageEmbeds(DiscordEmbeds.fromTemplate(tickets.panel(), Map.of()))
            .setComponents(ActionRow.of(menu.build()))
            .complete();
        return message("PANEL-OK");
    }

    public void onSelect(StringSelectInteractionEvent event) {
        DiscordCommunityConfig.Category category = category(event.getValues().get(0));
        if (category == null) {
            event.reply(message("TICKETS-DISABLED")).setEphemeral(true).queue();
            return;
        }
        if (category.question().isBlank()) {
            event.deferReply(true).queue();
            open(event.getHook(), event.getGuild(), event.getMember(), category, "");
            return;
        }

        TextInput input = TextInput.create("answer", cut(category.question(), MAX_LABEL), TextInputStyle.PARAGRAPH)
            .setRequiredRange(5, 1_000)
            .build();
        Modal modal = Modal.create(MODAL + category.id(), cut(category.name(), MAX_LABEL))
            .addComponents(ActionRow.of(input))
            .build();
        event.replyModal(modal).queue();
    }

    public void onModal(ModalInteractionEvent event) {
        DiscordCommunityConfig.Category category = category(event.getModalId().substring(MODAL.length()));
        if (category == null) {
            event.reply(message("TICKETS-DISABLED")).setEphemeral(true).queue();
            return;
        }
        String answer = event.getValue("answer") == null ? "" : event.getValue("answer").getAsString();
        event.deferReply(true).queue();
        open(event.getHook(), event.getGuild(), event.getMember(), category, answer);
    }

    public void onButton(ButtonInteractionEvent event) {
        String action = event.getComponentId().substring(PREFIX.length());
        if ("cancel".equals(action)) {
            event.deferEdit().queue();
            event.getHook().deleteOriginal().queue();
            return;
        }
        event.deferReply("close".equals(action)).queue();
        async(event.getHook(), () -> {
            Optional<CommunitySql.Ticket> found = sql.openTicket(event.getChannel().getId());
            if (found.isEmpty()) return message("TICKET-NOT-FOUND");

            CommunitySql.Ticket ticket = found.get();
            boolean owner = event.getUser().getId().equals(ticket.ownerId());
            if (!staff(event.getMember(), ticket.category()) && (!owner || "claim".equals(action))) {
                return message("NO-ACCESS");
            }
            return switch (action) {
                case "claim" -> claim(ticket, event.getUser().getId());
                case "close" -> {
                    confirmClose(event.getHook());
                    yield null;
                }
                case "confirm" -> close(event.getChannel().asTextChannel(), ticket, event.getUser().getId());
                default -> message("TICKET-NOT-FOUND");
            };
        });
    }

    private void confirmClose(InteractionHook hook) {
        hook.sendMessage(message("TICKET-CLOSE-CONFIRM"))
            .addActionRow(
                Button.danger(PREFIX + "confirm", message("BUTTON-CONFIRM")),
                Button.secondary(PREFIX + "cancel", message("BUTTON-CANCEL"))
            )
            .queue();
    }

    private void open(
        InteractionHook hook,
        Guild guild,
        Member member,
        DiscordCommunityConfig.Category category,
        String answer
    ) {
        if (guild == null || member == null) return;
        if (!opening.add(member.getId())) {
            hook.sendMessage(message("TICKET-WAIT")).queue();
            return;
        }
        async(hook, () -> {
            try {
                return create(guild, member, category, answer);
            } finally {
                opening.remove(member.getId());
            }
        });
    }

    private String create(Guild guild, Member member, DiscordCommunityConfig.Category category, String answer)
        throws SQLException {
        if (!sql.available()) return message("UNAVAILABLE");

        DiscordCommunityConfig.Tickets tickets = config().tickets();
        Optional<String> minecraft = minecraftName(member.getId());
        if (tickets.requireLinked() && minecraft.isEmpty()) return message("NOT-LINKED");
        if (countOpen(guild, member.getId()) >= tickets.maxOpen()) return message("TICKET-LIMIT");

        long elapsed = System.currentTimeMillis() - lastOpened.getOrDefault(member.getId(), 0L);
        if (elapsed < tickets.cooldownSeconds() * 1_000L) return message("TICKET-WAIT");

        long id = sql.createTicket(member.getId(), category.id());
        TextChannel channel = null;
        try {
            channel = createChannel(guild, member, category, id);
            sql.ticketChannel(id, channel.getId());
            welcome(channel, member, category, id, minecraft.orElse(NONE), answer);
        } catch (RuntimeException | SQLException ex) {
            sql.discardTicket(id);
            if (channel != null) channel.delete().queue(null, ignored -> {});
            proxy.logger().warn("Discord ticket failed (the bot needs Manage Channels): " + ex.getMessage());
            return message("TICKET-FAILED");
        }
        lastOpened.put(member.getId(), System.currentTimeMillis());
        return config().message("TICKET-OPENED", Map.of("channel", channel.getAsMention()));
    }

    private int countOpen(Guild guild, String ownerId) throws SQLException {
        int open = 0;
        for (CommunitySql.Ticket ticket : sql.openTickets(ownerId)) {
            if (ticket.channelId() != null && guild.getTextChannelById(ticket.channelId()) != null) open++;
            else sql.closeTicket(ticket.id(), null);
        }
        return open;
    }

    private TextChannel createChannel(Guild guild, Member member, DiscordCommunityConfig.Category category, long id) {
        Category parent = category.discordCategoryId().isBlank()
            ? null
            : guild.getCategoryById(category.discordCategoryId());
        String name = category
            .channelName()
            .replace("%number%", String.format(Locale.ROOT, "%04d", id))
            .replace("%user%", member.getUser().getName());
        var action = guild
            .createTextChannel(cut(name, MAX_TEXT), parent)
            .addMemberPermissionOverride(guild.getSelfMember().getIdLong(), ACCESS, null)
            .addMemberPermissionOverride(member.getIdLong(), ACCESS, null)
            .addRolePermissionOverride(guild.getIdLong(), null, EnumSet.of(Permission.VIEW_CHANNEL));
        for (Role role : staffRoles(guild, category)) {
            action = action.addRolePermissionOverride(role.getIdLong(), ACCESS, null);
        }
        return action.complete();
    }

    private void welcome(
        TextChannel channel,
        Member member,
        DiscordCommunityConfig.Category category,
        long id,
        String minecraft,
        String answer
    ) {
        Map<String, String> placeholders = Map.of(
            "number",
            String.valueOf(id),
            "mention",
            member.getAsMention(),
            "user",
            member.getUser().getName(),
            "category",
            category.name(),
            "player",
            minecraft,
            "answer",
            answer.isBlank() ? NONE : answer
        );
        StringBuilder mentions = new StringBuilder(member.getAsMention());
        for (Role role : staffRoles(channel.getGuild(), category)) mentions.append(' ').append(role.getAsMention());
        channel
            .sendMessage(mentions)
            .addEmbeds(DiscordEmbeds.fromTemplate(config().tickets().opened(), placeholders))
            .addActionRow(
                Button.primary(PREFIX + "claim", message("BUTTON-CLAIM")),
                Button.danger(PREFIX + "close", message("BUTTON-CLOSE"))
            )
            .complete();
    }

    private String claim(CommunitySql.Ticket ticket, String staffId) throws SQLException {
        if (!sql.claimTicket(ticket.id(), staffId)) return message("TICKET-ALREADY-CLAIMED");
        return config().message("TICKET-CLAIMED", Map.of("staff", "<@" + staffId + ">"));
    }

    private String close(TextChannel channel, CommunitySql.Ticket ticket, String closedBy) throws SQLException {
        if (!sql.closeTicket(ticket.id(), closedBy)) return message("TICKET-NOT-FOUND");

        int seconds = config().tickets().deleteAfterSeconds();
        boolean saved = saveTranscript(channel, ticket, closedBy);
        if (!saved) return message("TICKET-TRANSCRIPT-FAILED");

        channel
            .delete()
            .queueAfter(seconds, TimeUnit.SECONDS, null, err ->
                proxy.logger().warn("Ticket channel delete failed: " + err.getMessage())
            );
        return config().message("TICKET-CLOSED", Map.of("seconds", String.valueOf(seconds)));
    }

    private boolean saveTranscript(TextChannel channel, CommunitySql.Ticket ticket, String closedBy) {
        DiscordCommunityConfig.Tickets tickets = config().tickets();
        if (tickets.logChannelId().isBlank() && !tickets.transcriptToUser()) return true;

        DiscordCommunityConfig.Category category = tickets.categories().get(ticket.category());
        MessageEmbed embed = DiscordEmbeds.fromTemplate(
            tickets.closed(),
            Map.of(
                "number",
                String.valueOf(ticket.id()),
                "owner",
                "<@" + ticket.ownerId() + ">",
                "category",
                category == null ? ticket.category() : category.name(),
                "staff",
                ticket.claimedBy() == null ? NONE : "<@" + ticket.claimedBy() + ">",
                "closed_by",
                "<@" + closedBy + ">"
            )
        );
        String file = "ticket-" + ticket.id() + ".txt";
        byte[] transcript;
        try {
            transcript = transcript(channel).getBytes(StandardCharsets.UTF_8);
            if (!tickets.logChannelId().isBlank()) {
                TextChannel log = channel.getGuild().getTextChannelById(tickets.logChannelId());
                if (log == null) throw new IllegalStateException("LOG-CHANNEL-ID not found");
                log.sendMessageEmbeds(embed).addFiles(FileUpload.fromData(transcript, file)).complete();
            }
        } catch (RuntimeException ex) {
            proxy.logger().warn("Ticket transcript failed, channel kept: " + ex.getMessage());
            return false;
        }
        if (tickets.transcriptToUser()) {
            channel
                .getJDA()
                .retrieveUserById(ticket.ownerId())
                .flatMap(User::openPrivateChannel)
                .flatMap(dm -> dm.sendMessageEmbeds(embed).addFiles(FileUpload.fromData(transcript, file)))
                .queue(null, ignored -> {});
        }
        return true;
    }

    private static String transcript(TextChannel channel) {
        List<Message> messages = channel.getIterableHistory().takeAsync(TRANSCRIPT_MESSAGES).join();
        StringBuilder out = new StringBuilder();
        for (int i = messages.size() - 1; i >= 0; i--) {
            Message message = messages.get(i);
            out.append('[')
                .append(message.getTimeCreated().format(TIME))
                .append(" UTC] ")
                .append(message.getAuthor().getName())
                .append(": ")
                .append(message.getContentDisplay());
            for (Message.Attachment attachment : message.getAttachments()) {
                out.append(" [").append(attachment.getFileName()).append(' ').append(attachment.getUrl()).append(']');
            }
            for (MessageEmbed embed : message.getEmbeds()) {
                if (embed.getDescription() != null) out.append("\n    ").append(embed.getDescription().trim());
            }
            out.append('\n');
        }
        return out.toString();
    }

    private boolean staff(Member member, String categoryId) {
        if (member == null) return false;
        if (DiscordAccessPolicy.admin(bot.config(), member)) return true;

        DiscordCommunityConfig.Category category = config().tickets().categories().get(categoryId);
        if (category == null || category.staffRoleIds().isEmpty()) {
            return DiscordAccessPolicy.staff(bot.config(), member);
        }
        return member
            .getRoles()
            .stream()
            .anyMatch(role -> category.staffRoleIds().contains(role.getId()));
    }

    private List<Role> staffRoles(Guild guild, DiscordCommunityConfig.Category category) {
        DiscordConfig discord = bot.config();
        List<String> ids = category.staffRoleIds().isEmpty() ? discord.staffRoleIds() : category.staffRoleIds();
        return guild
            .getRoles()
            .stream()
            .filter(role -> ids.contains(role.getId()))
            .toList();
    }

    private Optional<String> minecraftName(String discordId) {
        if (proxy.discordLinks() == null) return Optional.empty();
        return proxy
            .discordLinks()
            .uuidByDiscord(discordId)
            .map(uuid -> new ProfileLookup(proxy.storage(), proxy.logger()).nameOf(uuid).orElse("?"));
    }

    private void async(InteractionHook hook, Work work) {
        proxy
            .platform()
            .asyncExecutor()
            .execute(() -> {
                String reply;
                try {
                    reply = work.run();
                } catch (Exception ex) {
                    proxy.logger().error("Discord ticket action failed", ex);
                    reply = message("UNAVAILABLE");
                }
                if (reply != null) hook.sendMessage(reply).queue();
            });
    }

    private DiscordCommunityConfig.Category category(String id) {
        DiscordCommunityConfig.Tickets tickets = config().tickets();
        return tickets.enabled() ? tickets.categories().get(id) : null;
    }

    private DiscordCommunityConfig config() {
        return proxy.configs().community();
    }

    private String message(String key) {
        return config().message(key, Map.of());
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    @FunctionalInterface
    private interface Work {
        String run() throws Exception;
    }
}
