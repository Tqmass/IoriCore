package us.iorilabs.proxy.discord.community;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.unions.MessageChannelUnion;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordCommunityConfig;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.DiscordBotService;
import us.iorilabs.proxy.discord.DiscordEmbeds;
import us.iorilabs.proxy.discord.command.DiscordAccessPolicy;
import us.iorilabs.proxy.player.ProfileLookup;

public final class TicketService {

    public static final String PREFIX = "ticket:";

    private static final String MODAL = PREFIX + "modal:";
    private static final String RATED = PREFIX + "rated:";
    private static final int MAX_COMMENT = 400;
    private static final int MAX_LABEL = 45;
    private static final int MAX_TEXT = 100;
    private static final String NONE = "—";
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
    private final TicketArchive archive;
    private final Set<String> opening = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> lastOpened = new ConcurrentHashMap<>();

    public TicketService(IoriProxy proxy, DiscordBotService bot, CommunitySql sql) {
        this.proxy = proxy;
        this.bot = bot;
        this.sql = sql;
        this.archive = new TicketArchive(proxy, sql);
    }

    public static List<SubcommandData> subcommands(DiscordCommunityConfig config) {
        List<SubcommandData> out = new ArrayList<>();
        for (String name : List.of("claim", "unclaim", "add", "remove", "close")) {
            String description = config.message("COMMAND-" + name.toUpperCase(Locale.ROOT), Map.of());
            SubcommandData data = new SubcommandData(name, cut(description, MAX_TEXT));
            if ("add".equals(name) || "remove".equals(name)) data.addOption(OptionType.USER, "user", "Discord", true);
            out.add(data);
        }
        return out;
    }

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
        if (event.getModalId().startsWith(RATED)) {
            onRated(event);
            return;
        }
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
        if (action.startsWith("rate:")) {
            askComment(event, action.substring("rate:".length()));
            return;
        }
        if (action.startsWith("score:")) {
            onScore(event, action.substring("score:".length()));
            return;
        }
        event.deferReply("close".equals(action)).queue();
        async(event.getHook(), () -> handle(action, event.getHook(), event.getChannel(), event.getMember(), null));
    }

    public void onSlash(SlashCommandInteractionEvent event) {
        String action = String.valueOf(event.getSubcommandName());
        Member target = event.getOption("user", OptionMapping::getAsMember);
        event.deferReply("close".equals(action)).queue();
        async(event.getHook(), () -> handle(action, event.getHook(), event.getChannel(), event.getMember(), target));
    }

    private String handle(
        String action,
        InteractionHook hook,
        MessageChannelUnion channel,
        Member member,
        Member target
    ) throws SQLException {
        Optional<CommunitySql.Ticket> found = sql.openTicket(channel.getId());
        if (found.isEmpty() || member == null) return message("TICKET-NOT-FOUND");

        CommunitySql.Ticket ticket = found.get();
        boolean owner = member.getId().equals(ticket.ownerId());
        boolean closing = "close".equals(action) || "confirm".equals(action);
        if (!staff(member, ticket.category()) && !(owner && closing)) return message("NO-ACCESS");

        return switch (action) {
            case "claim" -> claim(ticket, member.getId());
            case "unclaim" -> unclaim(ticket, member);
            case "add" -> addMember(channel.asTextChannel(), target);
            case "remove" -> removeMember(channel.asTextChannel(), ticket, target);
            case "close" -> {
                if (owner && config().tickets().rating()) askRating(hook);
                else confirmClose(hook);
                yield null;
            }
            case "confirm" -> close(channel.asTextChannel(), ticket, member.getId());
            default -> message("TICKET-NOT-FOUND");
        };
    }

    private void askRating(InteractionHook hook) {
        hook.sendMessage(message("TICKET-RATE"))
            .addActionRow(TicketArchive.stars(PREFIX + "rate:"))
            .addActionRow(
                Button.danger(PREFIX + "confirm", message("BUTTON-SKIP-RATING")),
                Button.secondary(PREFIX + "cancel", message("BUTTON-CANCEL"))
            )
            .queue();
    }

    private void askComment(ButtonInteractionEvent event, String stars) {
        TextInput input = TextInput.create(
            "comment",
            cut(message("RATING-COMMENT"), MAX_LABEL),
            TextInputStyle.PARAGRAPH
        )
            .setRequired(false)
            .setMaxLength(MAX_COMMENT)
            .build();
        event
            .replyModal(
                Modal.create(RATED + stars, cut(message("RATING-TITLE"), MAX_LABEL))
                    .addComponents(ActionRow.of(input))
                    .build()
            )
            .queue();
    }

    private void onRated(ModalInteractionEvent event) {
        int stars = Integer.parseInt(event.getModalId().substring(RATED.length()));
        String comment = event.getValue("comment") == null ? "" : event.getValue("comment").getAsString().trim();
        event.deferReply().queue();
        async(event.getHook(), () -> {
            Optional<CommunitySql.Ticket> ticket = sql.openTicket(event.getChannel().getId());
            if (ticket.isEmpty()) return message("TICKET-NOT-FOUND");
            if (!event.getUser().getId().equals(ticket.get().ownerId())) return message("NO-ACCESS");

            sql.rateTicket(ticket.get().id(), ticket.get().ownerId(), stars, comment);
            return close(event.getChannel().asTextChannel(), ticket.get(), event.getUser().getId());
        });
    }

    private void onScore(ButtonInteractionEvent event, String value) {
        String[] parts = value.split("-");
        long id = Long.parseLong(parts[0]);
        int stars = Integer.parseInt(parts[1]);
        event.deferEdit().queue();
        async(event.getHook(), () -> {
            if (sql.rateTicket(id, event.getUser().getId(), stars, null)) archive.refresh(event.getJDA(), id);
            event.getHook().editOriginal(message("TICKET-RATED")).setComponents().queue();
            return null;
        });
    }

    private String unclaim(CommunitySql.Ticket ticket, Member member) throws SQLException {
        boolean claimer = member.getId().equals(ticket.claimedBy());
        if (!claimer && !DiscordAccessPolicy.admin(bot.config(), member)) return message("TICKET-NOT-YOURS");
        return sql.releaseTicket(ticket.id()) ? message("TICKET-UNCLAIMED") : message("TICKET-NOT-YOURS");
    }

    private String addMember(TextChannel channel, Member target) {
        if (target == null) return message("MEMBER-NOT-FOUND");
        channel.upsertPermissionOverride(target).grant(ACCESS).complete();
        return config().message("MEMBER-ADDED", Map.of("user", target.getAsMention()));
    }

    private String removeMember(TextChannel channel, CommunitySql.Ticket ticket, Member target) {
        if (target == null) return message("MEMBER-NOT-FOUND");
        boolean keeps = target.getId().equals(ticket.ownerId()) || target.equals(channel.getGuild().getSelfMember());
        PermissionOverride override = channel.getPermissionOverride(target);
        if (keeps || override == null) return message("MEMBER-NOT-REMOVABLE");

        override.delete().complete();
        return config().message("MEMBER-REMOVED", Map.of("user", target.getAsMention()));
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
        String staff = staffRoles(channel.getGuild(), category)
            .stream()
            .map(Role::getAsMention)
            .collect(Collectors.joining(" "));
        String text = category
            .openMessage()
            .replace("%mention%", member.getAsMention())
            .replace("%staff%", staff)
            .replace("%category%", category.name())
            .replace("%number%", String.valueOf(id))
            .trim();
        channel
            .sendMessage(text)
            .addEmbeds(DiscordEmbeds.fromTemplate(category.opened(), placeholders))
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
        if (!archive.save(channel, sql.ticket(ticket.id()).orElse(ticket))) return message("TICKET-TRANSCRIPT-FAILED");

        channel
            .delete()
            .queueAfter(seconds, TimeUnit.SECONDS, null, err ->
                proxy.logger().warn("Ticket channel delete failed: " + err.getMessage())
            );
        return config().message("TICKET-CLOSED", Map.of("seconds", String.valueOf(seconds)));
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
