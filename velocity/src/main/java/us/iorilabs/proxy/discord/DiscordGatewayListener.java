package us.iorilabs.proxy.discord;

import java.util.Map;
import java.util.Optional;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.member.update.GuildMemberUpdateBoostTimeEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.community.GiveawayService;
import us.iorilabs.proxy.discord.community.TicketService;
import us.iorilabs.proxy.discord.enums.DiscordChannelKey;
import us.iorilabs.proxy.staffreg.StaffButtonId;
import us.iorilabs.proxy.staffreg.StaffRegService;

public final class DiscordGatewayListener extends ListenerAdapter {

    private final DiscordBotService bot;

    public DiscordGatewayListener(DiscordBotService bot) {
        this.bot = bot;
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.getAuthor().isBot() || !event.isFromGuild()) return;

        DiscordConfig config = bot.config();
        if (config == null || !config.enabled()) return;

        String staffChatId = config.channel(DiscordChannelKey.STAFF_CHAT.id());
        if (!staffChatId.isBlank() && staffChatId.equals(event.getChannel().getId())) {
            String content = event.getMessage().getContentDisplay();
            if (content != null && !content.isBlank()) {
                bot.relayDiscordStaffChat(event.getAuthor().getEffectiveName(), content);
            }
            return;
        }

        if (bot.router() != null) bot.router().onPrefix(event);
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (bot.router() != null) bot.router().onSlash(event);
    }

    @Override
    public void onCommandAutoCompleteInteraction(CommandAutoCompleteInteractionEvent event) {
        if (bot.router() != null) bot.router().onAutoComplete(event);
    }

    @Override
    public void onStringSelectInteraction(StringSelectInteractionEvent event) {
        if (bot.tickets() != null && event.getComponentId().startsWith(TicketService.PREFIX)) {
            bot.tickets().onSelect(event);
        }
    }

    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        if (bot.tickets() != null && event.getModalId().startsWith(TicketService.PREFIX)) {
            bot.tickets().onModal(event);
        }
    }

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        if (event.getComponentId().startsWith(TicketService.PREFIX)) {
            if (bot.tickets() != null) bot.tickets().onButton(event);
            return;
        }
        if (event.getComponentId().startsWith(GiveawayService.PREFIX)) {
            if (bot.giveaways() != null) bot.giveaways().onButton(event);
            return;
        }

        Optional<StaffButtonId> button = StaffButtonId.parse(event.getComponentId());
        if (button.isEmpty()) return;

        StaffRegService staff = IoriProxy.get() == null ? null : IoriProxy.get().staffReg();
        if (staff == null) {
            event.reply(bot.config().reply("ERROR", Map.of())).setEphemeral(true).queue();
            return;
        }
        event.deferEdit().queue();
        staff.onButton(button.get(), event.getUser().getId()).thenAccept(key -> {
            String text = bot.config().reply(key, Map.of());
            if ("AUTH-NOT-YOURS".equals(key) || "ERROR".equals(key)) {
                event.getHook().sendMessage(text).setEphemeral(true).queue();
                return;
            }
            event.getHook().editOriginal(text).setComponents().queue();
        });
    }

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent event) {
        bot.onGuildMemberJoin(event.getMember());
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        bot.onGuildMemberRemove(event.getMember());
    }

    @Override
    public void onGuildMemberUpdateBoostTime(GuildMemberUpdateBoostTimeEvent event) {
        if (event.getNewTimeBoosted() == null) return;
        Member member = event.getMember();
        var guild = member.getGuild();
        bot.emitBoost(
            member.getEffectiveName(),
            member.getUser().getEffectiveAvatarUrl(),
            guild.getBoostCount(),
            guild.getName()
        );
    }
}
