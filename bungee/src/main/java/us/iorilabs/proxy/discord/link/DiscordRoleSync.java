package us.iorilabs.proxy.discord.link;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.DiscordBotService;

@RequiredArgsConstructor
public final class DiscordRoleSync {

    private static final int MAX_NICKNAME = 32;

    private final IoriProxy proxy;
    private final DiscordBotService bot;

    public void apply(UUID uuid, String name, String discordId) {
        DiscordConfig.LinkBlock link = bot.config().link();
        withMember(discordId, (guild, member) -> {
            give(guild, member, link.linkedRoleId());
            syncRank(guild, member, link, uuid);
            syncNickname(guild, member, link, name);
        });
    }

    public void clear(String discordId) {
        DiscordConfig.LinkBlock link = bot.config().link();
        withMember(discordId, (guild, member) -> {
            take(guild, member, link.linkedRoleId());
            new LinkedHashSet<>(link.rankRoles().values()).forEach(role -> take(guild, member, role));
            if (link.syncNickname() && guild.getSelfMember().canInteract(member)) {
                member.modifyNickname(null).queue(null, this::warn);
            }
        });
    }

    private void syncRank(Guild guild, Member member, DiscordConfig.LinkBlock link, UUID uuid) {
        if (link.rankRoles().isEmpty() || proxy.luckPerms() == null) return;

        String group = proxy.luckPerms().getPrimaryGroup(uuid);
        if (group.isBlank()) return;

        String wanted = link.rankRole(group);
        Set<String> managed = new LinkedHashSet<>(link.rankRoles().values());
        managed.remove(wanted);
        managed.forEach(role -> take(guild, member, role));
        give(guild, member, wanted);
    }

    private void syncNickname(Guild guild, Member member, DiscordConfig.LinkBlock link, String name) {
        if (!link.syncNickname() || name == null || !guild.getSelfMember().canInteract(member)) return;

        String nickname = link.nicknameFormat().replace("%player%", name).trim();
        if (nickname.length() > MAX_NICKNAME) nickname = nickname.substring(0, MAX_NICKNAME);
        if (nickname.isEmpty() || nickname.equals(member.getEffectiveName())) return;
        member.modifyNickname(nickname).queue(null, this::warn);
    }

    private void withMember(String discordId, MemberAction action) {
        if (discordId == null || discordId.isBlank() || !bot.ready()) return;
        Guild guild = bot.guild();
        if (guild == null) return;

        guild.retrieveMemberById(discordId).queue(
            member -> {
                try {
                    action.accept(guild, member);
                } catch (RuntimeException ex) {
                    warn(ex);
                }
            },
            ignored -> {}
        );
    }

    private void give(Guild guild, Member member, String roleId) {
        Role role = manageable(guild, roleId);
        if (role != null && !member.getRoles().contains(role)) {
            guild.addRoleToMember(member, role).queue(null, this::warn);
        }
    }

    private void take(Guild guild, Member member, String roleId) {
        Role role = manageable(guild, roleId);
        if (role != null && member.getRoles().contains(role)) {
            guild.removeRoleFromMember(member, role).queue(null, this::warn);
        }
    }

    private Role manageable(Guild guild, String roleId) {
        if (roleId == null || roleId.isBlank()) return null;
        Role role = guild.getRoleById(roleId);
        if (role == null) return null;
        if (guild.getSelfMember().canInteract(role)) return role;
        proxy.logger().warn("Discord role " + role.getName() + " is above the bot role; it cannot be managed");
        return null;
    }

    private void warn(Throwable error) {
        proxy.logger().warn("Discord role sync failed: " + error.getMessage());
    }

    @FunctionalInterface
    private interface MemberAction {
        void accept(Guild guild, Member member);
    }
}
