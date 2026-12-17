package us.iorilabs.bukkit.punishment.command;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.punishment.Punishment;
import us.iorilabs.bukkit.punishment.PunishmentActions;
import us.iorilabs.bukkit.punishment.PunishmentNotice;
import us.iorilabs.bukkit.punishment.PunishmentService;
import us.iorilabs.bukkit.punishment.enums.PunishmentStatus;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class HistoryCommand extends CommandParent {

    private static final String PERMISSION = "ioricore.punish.history";
    private static final int PAGE_SIZE = 6;

    private final IoriCorePlugin plugin;
    private final CoreLanguage language;
    private final PunishmentService punishments;

    public HistoryCommand(IoriCorePlugin plugin, PunishmentService punishments) {
        super("history", Collections.singletonList("historial"), PERMISSION);
        this.plugin = plugin;
        this.language = plugin.language();
        this.punishments = punishments;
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

        int page = args.length > 1 ? page(args[1]) : 1;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            OfflinePlayer target = PunishmentActions.resolveTarget(args[0]);
            if (target == null || target.getUniqueId() == null) {
                source.sendMessage(language.raw(source, "PUNISHMENTS.PLAYER-NOT-FOUND", Map.of("player", args[0])));
                return;
            }
            String name = target.getName() == null ? args[0] : target.getName();
            show(source, name, punishments.history(target.getUniqueId()), page);
        });
    }

    private void show(CommandSource source, String name, List<Punishment> entries, int requested) {
        if (entries.isEmpty()) {
            source.sendMessage(language.raw(source, "PUNISHMENTS.HISTORY.EMPTY", Map.of("player", name)));
            return;
        }

        int pages = (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = Math.min(requested, pages);
        Map<String, String> info = Map.of(
            "player",
            name,
            "total",
            String.valueOf(entries.size()),
            "page",
            String.valueOf(page),
            "pages",
            String.valueOf(pages)
        );
        language.list(source, "PUNISHMENTS.HISTORY.HEADER", info).forEach(source::sendMessage);
        SimpleDateFormat dates = new SimpleDateFormat(language.plain("PUNISHMENTS.HISTORY.DATE-FORMAT"), Locale.ROOT);
        for (Punishment entry : entries.subList((page - 1) * PAGE_SIZE, Math.min(entries.size(), page * PAGE_SIZE))) {
            Map<String, String> line = Map.of(
                "id",
                String.valueOf(entry.id()),
                "type",
                PunishmentNotice.type(language, null, entry.type()),
                "reason",
                entry.reason() == null ? "" : entry.reason(),
                "actor",
                entry.actorName() == null ? "Console" : entry.actorName(),
                "date",
                dates.format(new Date(entry.createdAt())),
                "status",
                status(source, entry)
            );
            language.list(source, "PUNISHMENTS.HISTORY.ENTRY", line).forEach(source::sendMessage);
        }
        language.list(source, "PUNISHMENTS.HISTORY.FOOTER", info).forEach(source::sendMessage);
    }

    private String status(CommandSource source, Punishment entry) {
        if (entry.status() == PunishmentStatus.REVOKED) {
            String by = entry.revokedBy() == null || entry.revokedBy().isEmpty() ? "?" : entry.revokedBy();
            return language.raw(source, "PUNISHMENTS.HISTORY.REVOKED", Map.of("actor", by));
        }
        if (!PunishmentService.active(entry)) return language.raw(source, "PUNISHMENTS.HISTORY.EXPIRED");
        return language.raw(
            source,
            "PUNISHMENTS.HISTORY.ACTIVE",
            Map.of("expires", PunishmentNotice.expires(language, null, entry.expiresAt()))
        );
    }

    private static int page(String raw) {
        try {
            return Math.max(1, Integer.parseInt(raw));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1) return Collections.emptyList();
        return PunishmentActions.suggestPlayers(source, args.length == 0 ? "" : args[0]);
    }

    @Override
    protected void sendUsage(CommandSource source) {
        language.list(source, "PUNISHMENTS.HISTORY.USAGE").forEach(source::sendMessage);
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
