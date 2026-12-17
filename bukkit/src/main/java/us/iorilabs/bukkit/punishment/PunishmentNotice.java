package us.iorilabs.bukkit.punishment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import us.iorilabs.api.punishment.PunishmentType;
import us.iorilabs.bukkit.language.CoreLanguage;

public final class PunishmentNotice {

    private static final String HIDDEN = "\u0000";

    private PunishmentNotice() {}

    public static void deliver(CoreLanguage language, Punishment punishment) {
        Player target = punishment.targetId() == null ? null : Bukkit.getPlayer(punishment.targetId());
        if (target != null) notifyTarget(language, punishment, target);
        if (punishment.targetIp() != null) kickAddress(language, punishment);
        if (punishment.silent()) return;

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.hasPermission("ioricore.staff") || online.hasPermission("ioricore.admin")) {
                lines(language, online, "PUNISHMENTS.BROADCAST", punishment).forEach(online::sendMessage);
            }
        }
    }

    private static void kickAddress(CoreLanguage language, Punishment punishment) {
        for (Player online : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            if (!punishment.targetIp().equals(IpAddresses.of(online))) continue;
            online.kickPlayer(screen(language, online, "PUNISHMENTS.BAN.SCREEN", punishment));
        }
    }

    public static void unmuted(CoreLanguage language, Punishment punishment) {
        Player target = punishment.targetId() == null ? null : Bukkit.getPlayer(punishment.targetId());
        if (target == null) return;
        lines(language, target, "PUNISHMENTS.UNMUTE.NOTIFY", punishment).forEach(target::sendMessage);
    }

    private static void notifyTarget(CoreLanguage language, Punishment punishment, Player target) {
        switch (punishment.type()) {
            case BAN:
            case TEMPBAN:
            case BLACKLIST:
                target.kickPlayer(screen(language, target, "PUNISHMENTS.BAN.SCREEN", punishment));
                return;
            case KICK:
                target.kickPlayer(screen(language, target, "PUNISHMENTS.KICK.SCREEN", punishment));
                return;
            case MUTE:
            case TEMPMUTE:
                lines(language, target, "PUNISHMENTS.MUTE.NOTIFY", punishment).forEach(target::sendMessage);
                return;
            case WARN:
                lines(language, target, "PUNISHMENTS.WARN.NOTIFY", punishment).forEach(target::sendMessage);
                return;
            default:
        }
    }

    public static String screen(CoreLanguage language, CommandSender viewer, String key, Punishment punishment) {
        return String.join("\n", lines(language, viewer, key, punishment));
    }

    private static List<String> lines(CoreLanguage language, CommandSender viewer, String key, Punishment punishment) {
        return language
            .list(viewer, key, placeholders(language, viewer, punishment))
            .stream()
            .filter(line -> !line.contains(HIDDEN))
            .collect(Collectors.toList());
    }

    public static Map<String, String> placeholders(CoreLanguage language, CommandSender viewer, Punishment punishment) {
        String actor = punishment.revokedBy() == null ? punishment.actorName() : punishment.revokedBy();
        Map<String, String> values = new HashMap<>();
        values.put("player", punishment.targetName() == null ? "?" : punishment.targetName());
        values.put("actor", actor == null || actor.isEmpty() ? "Console" : actor);
        values.put("reason", punishment.reason() == null ? "" : punishment.reason());
        values.put("type", type(language, viewer, punishment));
        values.put("id", String.valueOf(Math.max(0L, punishment.id())));
        values.put(
            "expires",
            punishment.type() == PunishmentType.KICK || punishment.type() == PunishmentType.WARN
                ? HIDDEN
                : expires(language, viewer, punishment.expiresAt())
        );
        return values;
    }

    public static String type(CoreLanguage language, CommandSender viewer, Punishment punishment) {
        if (punishment.targetIp() == null) return type(language, viewer, punishment.type());
        return language.raw(viewer, "PUNISHMENTS.TYPES.IP-" + punishment.type().name());
    }

    public static String type(CoreLanguage language, CommandSender viewer, PunishmentType type) {
        return language.raw(viewer, "PUNISHMENTS.TYPES." + (type == null ? PunishmentType.BAN : type).name());
    }

    public static String expires(CoreLanguage language, CommandSender viewer, long expiresAt) {
        if (expiresAt <= 0L) return language.raw(viewer, "PUNISHMENTS.EXPIRES-NEVER");

        long seconds = Math.max(0L, expiresAt - System.currentTimeMillis() + 999L) / 1000L;
        long days = seconds / 86_400L;
        long hours = (seconds % 86_400L) / 3_600L;
        long minutes = (seconds % 3_600L) / 60L;
        if (days > 0L) return join(days, "d", hours, "h");
        if (hours > 0L) return join(hours, "h", minutes, "m");
        if (minutes > 0L) return join(minutes, "m", seconds % 60L, "s");
        return seconds + "s";
    }

    private static String join(long major, String majorUnit, long minor, String minorUnit) {
        return minor == 0L ? major + majorUnit : major + majorUnit + " " + minor + minorUnit;
    }
}
