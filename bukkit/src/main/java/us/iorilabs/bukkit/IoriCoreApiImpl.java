package us.iorilabs.bukkit;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import us.iorilabs.api.IoriCoreApi;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.api.player.PlayerStats;
import us.iorilabs.api.punishment.PunishmentRecord;
import us.iorilabs.bukkit.modules.economy.EconomyModule;
import us.iorilabs.bukkit.modules.economy.EconomyService;
import us.iorilabs.bukkit.punishment.Punishment;
import us.iorilabs.bukkit.punishment.PunishmentService;
import us.iorilabs.bukkit.punishment.PunishmentsModule;
import us.iorilabs.bukkit.ranks.RankDisplay;
import us.iorilabs.bukkit.ranks.RanksModule;

@RequiredArgsConstructor
final class IoriCoreApiImpl implements IoriCoreApi {

    private final IoriCorePlugin plugin;

    @Override
    public String serverName() {
        return plugin.serverName();
    }

    @Override
    public double balance(UUID playerId) {
        EconomyService economy = economy();
        return economy == null || playerId == null ? 0D : economy.balance(playerId);
    }

    @Override
    public boolean deposit(UUID playerId, double amount) {
        EconomyService economy = economy();
        return economy != null && valid(playerId, amount) && economy.deposit(playerId, amount);
    }

    @Override
    public boolean withdraw(UUID playerId, double amount) {
        EconomyService economy = economy();
        return economy != null && valid(playerId, amount) && economy.withdraw(playerId, amount);
    }

    @Override
    public String formatMoney(double amount) {
        EconomyService economy = economy();
        return economy == null ? String.valueOf(amount) : economy.format(amount);
    }

    @Override
    public String rank(UUID playerId) {
        RankDisplay display = display(playerId);
        return display == null || display.key() == null ? "" : display.key();
    }

    @Override
    public String rankPrefix(UUID playerId) {
        RankDisplay display = display(playerId);
        return display == null || display.prefix() == null ? "" : display.prefix();
    }

    @Override
    public boolean banned(UUID playerId) {
        PunishmentService punishments = punishmentService();
        return punishments != null && punishments.isBanned(playerId);
    }

    @Override
    public boolean muted(UUID playerId) {
        PunishmentService punishments = punishmentService();
        return punishments != null && punishments.isMuted(playerId);
    }

    @Override
    public List<PunishmentRecord> punishments(UUID playerId) {
        PunishmentService punishments = punishmentService();
        if (punishments == null || playerId == null) return Collections.emptyList();
        return punishments.history(playerId).stream().map(IoriCoreApiImpl::record).collect(Collectors.toList());
    }

    @Override
    public PlayerStats stats(UUID playerId) {
        return plugin.stats().get(playerId);
    }

    private static boolean valid(UUID playerId, double amount) {
        return playerId != null && amount > 0D && !Double.isNaN(amount) && !Double.isInfinite(amount);
    }

    private static PunishmentRecord record(Punishment punishment) {
        return PunishmentRecord.builder()
            .id(punishment.id())
            .type(punishment.type())
            .playerId(punishment.targetId())
            .playerName(punishment.targetName())
            .staffName(punishment.actorName())
            .reason(punishment.reason())
            .createdAt(punishment.createdAt())
            .expiresAt(punishment.expiresAt())
            .active(PunishmentService.active(punishment))
            .revokedBy(punishment.revokedBy() == null ? "" : punishment.revokedBy())
            .build();
    }

    private EconomyService economy() {
        EconomyModule module = plugin.modules() == null ? null : plugin.modules().get(ModuleId.ECONOMY);
        return module == null || !module.enabled() ? null : module.service();
    }

    private PunishmentService punishmentService() {
        PunishmentsModule module = plugin.modules() == null ? null : plugin.modules().get(ModuleId.PUNISHMENTS);
        return module == null || !module.enabled() ? null : module.punishments();
    }

    private RankDisplay display(UUID playerId) {
        RanksModule module = plugin.modules() == null ? null : plugin.modules().get(ModuleId.RANKS);
        if (module == null || !module.enabled() || module.ranks() == null || playerId == null) return null;
        return module.ranks().display(Bukkit.getPlayer(playerId));
    }
}
