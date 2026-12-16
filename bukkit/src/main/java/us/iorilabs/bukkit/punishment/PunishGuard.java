package us.iorilabs.bukkit.punishment;

import java.util.Locale;
import java.util.UUID;
import lombok.experimental.UtilityClass;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.ranks.Rank;
import us.iorilabs.bukkit.ranks.RankService;
import us.iorilabs.bukkit.ranks.RanksModule;
import us.iorilabs.proxy.commands.CommandSource;

@UtilityClass
public class PunishGuard {

    public static final String BYPASS = "ioricore.punish.bypass";
    public static final String EXEMPT = "ioricore.punish.exempt";
    public static final String RANK_BYPASS = "ioricore.ranks.grant.any";

    public static String permissionFor(String type) {
        String value = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (value.contains("BAN") || value.equals("BLACKLIST")) return "ioricore.punish.ban";
        if (value.contains("MUTE")) return "ioricore.punish.mute";
        if (value.contains("WARN")) return "ioricore.punish.warn";
        if (value.contains("KICK")) return "ioricore.punish.kick";
        return "ioricore.admin";
    }

    public static boolean mayUse(Player actor, String type) {
        return actor.hasPermission("ioricore.admin") || actor.hasPermission(permissionFor(type));
    }

    public static boolean canTarget(CommandSource source, OfflinePlayer target) {
        if (source.isConsole() || source.hasPermission(BYPASS)) return true;
        return canTarget(source.uuidOrNull(), target);
    }

    public static boolean canTarget(Player actor, OfflinePlayer target) {
        if (actor.hasPermission(BYPASS)) return true;
        return canTarget(actor.getUniqueId(), target);
    }

    public static boolean canGrant(CommandSource source, Rank rank) {
        if (source.isConsole() || source.hasPermission(RANK_BYPASS)) return true;
        RankService ranks = ranks();
        UUID actorId = source.uuidOrNull();
        if (ranks == null || actorId == null || rank == null) return false;

        Rank own = ranks.active(actorId);
        return own != null && rank.weight() < own.weight();
    }

    private static boolean canTarget(UUID actorId, OfflinePlayer target) {
        if (target == null) return true;
        if (actorId != null && actorId.equals(target.getUniqueId())) return false;

        Player online = target.getPlayer();
        if (online != null && online.hasPermission(EXEMPT)) return false;

        RankService ranks = ranks();
        if (ranks == null || actorId == null) return true;

        Rank own = ranks.active(actorId);
        Rank theirs = ranks.active(target.getUniqueId());
        if (own == null || theirs == null) return true;
        if (theirs.weight() > own.weight()) return false;
        return theirs.weight() < own.weight() || theirs.defaultRank();
    }

    private static RankService ranks() {
        IoriCorePlugin plugin = JavaPlugin.getPlugin(IoriCorePlugin.class);
        if (plugin.modules() == null) return null;
        RanksModule module = plugin.modules().get(ModuleId.RANKS);
        return module == null ? null : module.ranks();
    }
}
