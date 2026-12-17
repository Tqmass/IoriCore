package us.iorilabs.proxy.discord.command;

import java.util.List;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.Channel;
import net.dv8tion.jda.api.entities.channel.attribute.ICategorizableChannel;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.discord.enums.DiscordAccess;

@UtilityClass
public class DiscordAccessPolicy {

    public static boolean allows(DiscordConfig config, Member member, DiscordAccess required) {
        return switch (required) {
            case EVERYONE -> true;
            case STAFF -> staff(config, member);
            case ADMIN -> admin(config, member);
            case DISABLED -> false;
        };
    }

    public static boolean admin(DiscordConfig config, Member member) {
        if (member == null) return false;
        if (config.adminRoleIds().isEmpty()) return member.hasPermission(Permission.ADMINISTRATOR);
        return hasRole(member, config.adminRoleIds());
    }

    public static boolean staff(DiscordConfig config, Member member) {
        if (member == null) return false;
        if (admin(config, member)) return true;
        if (config.staffRoleIds().isEmpty()) {
            return member.hasPermission(Permission.MODERATE_MEMBERS) || member.hasPermission(Permission.BAN_MEMBERS);
        }
        return hasRole(member, config.staffRoleIds());
    }

    private static boolean hasRole(Member member, List<String> ids) {
        return member
            .getRoles()
            .stream()
            .anyMatch(role -> ids.contains(role.getId()));
    }

    public static boolean inChannel(Channel channel, List<String> allowed) {
        if (allowed.isEmpty()) return true;
        if (allowed.contains(channel.getId())) return true;
        if (channel instanceof ThreadChannel thread) return inChannel(thread.getParentChannel(), allowed);
        return (
            channel instanceof ICategorizableChannel categorized && allowed.contains(categorized.getParentCategoryId())
        );
    }
}
