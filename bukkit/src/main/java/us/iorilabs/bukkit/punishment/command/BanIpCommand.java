package us.iorilabs.bukkit.punishment.command;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.punishment.IpAddresses;
import us.iorilabs.bukkit.punishment.PunishGuard;
import us.iorilabs.bukkit.punishment.Punishment;
import us.iorilabs.bukkit.punishment.PunishmentActions;
import us.iorilabs.bukkit.punishment.PunishmentNotice;
import us.iorilabs.bukkit.punishment.PunishmentService;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class BanIpCommand extends CommandParent {

    private static final String PERMISSION = "ioricore.punish.banip";
    private static final List<String> DURATIONS = List.of("1h", "1d", "7d", "30d");

    private final IoriCorePlugin plugin;
    private final CoreLanguage language;
    private final PunishmentService punishments;

    public BanIpCommand(IoriCorePlugin plugin, PunishmentService punishments) {
        super("banip", List.of("ipban", "tempbanip"), PERMISSION);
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

        PunishmentActions.ParsedArgs parsed = PunishmentActions.parse(args, "tempbanip".equalsIgnoreCase(label));
        if (parsed == null || parsed.invalidDuration()) {
            sendUsage(source);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> resolve(source, parsed));
    }

    private void resolve(CommandSource source, PunishmentActions.ParsedArgs parsed) {
        String input = parsed.target();
        boolean rawIp = IpAddresses.valid(input);
        OfflinePlayer target = rawIp ? null : PunishmentActions.resolveTarget(input);
        String ip = rawIp ? input : ipOf(target);
        if (ip == null) {
            source.sendMessage(language.raw(source, "PUNISHMENTS.BANIP.UNKNOWN-IP", Map.of("player", input)));
            return;
        }
        if (!IpAddresses.bannable(ip)) {
            source.sendMessage(language.raw(source, "PUNISHMENTS.BANIP.LOCAL-IP"));
            return;
        }
        if (punishments.activeIpBan(ip).isPresent()) {
            source.sendMessage(language.raw(source, "PUNISHMENTS.BANIP.ALREADY", Map.of("player", input)));
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> apply(source, parsed, target, ip));
    }

    private void apply(CommandSource source, PunishmentActions.ParsedArgs parsed, OfflinePlayer target, String ip) {
        if (!PunishGuard.canTarget(source, target)) {
            source.sendMessage(language.raw(source, "PUNISHMENTS.CANNOT-TARGET", Map.of("player", parsed.target())));
            return;
        }

        UUID targetId = target == null ? null : target.getUniqueId();
        String name = target == null || target.getName() == null ? parsed.target() : target.getName();
        Punishment punishment = punishments.punishIp(
            targetId,
            name.length() > 16 ? null : name,
            ip,
            source.uuidOrNull(),
            source.name(),
            parsed.reason(),
            parsed.durationMillis() > 0L ? System.currentTimeMillis() + parsed.durationMillis() : 0L,
            parsed.silent()
        );
        Map<String, String> placeholders = PunishmentNotice.placeholders(language, null, punishment);
        source.sendMessage(language.raw(source, "PUNISHMENTS.BANIP.SUCCESS", placeholders));
        PunishmentNotice.deliver(language, punishment);
    }

    private String ipOf(OfflinePlayer target) {
        if (target == null) return null;
        String current = IpAddresses.of(target.getPlayer());
        return IpAddresses.bannable(current) ? current : punishments.lastIp(target.getUniqueId()).orElse(current);
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length <= 1) return PunishmentActions.suggestPlayers(source, args.length == 0 ? "" : args[0]);
        if (args.length > 2) return Collections.emptyList();
        return DURATIONS.stream()
            .filter(duration -> duration.startsWith(args[1].toLowerCase(Locale.ROOT)))
            .toList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        language.list(source, "PUNISHMENTS.BANIP.USAGE").forEach(source::sendMessage);
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
