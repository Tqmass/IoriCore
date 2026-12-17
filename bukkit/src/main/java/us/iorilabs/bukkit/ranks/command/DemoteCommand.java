package us.iorilabs.bukkit.ranks.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.punishment.PunishGuard;
import us.iorilabs.bukkit.ranks.Rank;
import us.iorilabs.bukkit.ranks.RankService;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class DemoteCommand extends CommandParent {

    private static final String PERMISSION = "ioricore.ranks.demote";

    private final IoriCorePlugin plugin;
    private final CoreLanguage language;
    private final RankService ranks;

    public DemoteCommand(IoriCorePlugin plugin, RankService ranks) {
        super("demote", Collections.emptyList(), PERMISSION);
        this.plugin = plugin;
        this.language = plugin.language();
        this.ranks = ranks;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (!source.hasPermission(PERMISSION) && !source.hasPermission("ioricore.admin")) {
            source.sendMessage(noPermissionMessage());
            return;
        }
        if (args.length == 0) {
            sendUsage(source);
            return;
        }
        if (!ranks.grants().available()) {
            source.sendMessage(language.raw(source, "RANKS.GRANTS-UNAVAILABLE"));
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> demote(source, args));
    }

    private void demote(CommandSource source, String[] args) {
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        UUID playerId = target.getUniqueId();
        String name = target.getName() == null ? args[0] : target.getName();
        if (!ranks.grants().loaded(playerId)) ranks.grants().load(playerId);

        Rank current = ranks.active(playerId);
        if (current == null || current.defaultRank()) {
            source.sendMessage(language.raw(source, "RANKS.DEMOTE-NONE", "player", name));
            return;
        }
        if (!PunishGuard.canGrant(source, current)) {
            source.sendMessage(language.raw(source, "RANKS.GRANT-HIERARCHY", "rank", current.key()));
            return;
        }

        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        if (reason.isEmpty()) reason = language.raw(source, "RANKS.REASON-DEMOTED");
        Optional<Rank> lower = below(current);
        if (ranks.ungrant(playerId, current, source.name(), reason) <= 0) {
            source.sendMessage(language.raw(source, "RANKS.UNGRANT-NONE", "player", name, "rank", current.key()));
            return;
        }
        if (lower.isPresent()) ranks.grant(playerId, lower.get(), 0L, source.name(), reason);

        String next = lower.orElseGet(ranks::defaultRank).key();
        source.sendMessage(
            language.raw(source, "RANKS.DEMOTE-OK", "player", name, "from", current.key(), "to", next, "reason", reason)
        );
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) {
            online.sendMessage(language.raw(online, "RANKS.DEMOTE-NOTIFY", "rank", next, "reason", reason));
        }
    }

    private Optional<Rank> below(Rank current) {
        return ranks
            .all()
            .stream()
            .filter(rank -> rank.type() == current.type() && !rank.defaultRank())
            .filter(rank -> rank.weight() < current.weight())
            .max(Comparator.comparingInt(Rank::weight));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1) return Collections.emptyList();
        return EssentialsPlayers.suggestOnline(source, args.length == 0 ? "" : args[0]);
    }

    @Override
    protected void sendUsage(CommandSource source) {
        source.sendMessage(language.raw(source, "RANKS.DEMOTE-USAGE"));
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
