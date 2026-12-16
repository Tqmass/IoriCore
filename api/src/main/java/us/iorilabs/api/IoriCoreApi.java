package us.iorilabs.api;

import java.util.List;
import java.util.UUID;
import us.iorilabs.api.player.PlayerStats;
import us.iorilabs.api.punishment.PunishmentRecord;

/**
 * Public API of IoriCore. Get it with {@link IoriCoreProvider#get()} or the Bukkit ServicesManager.
 */
public interface IoriCoreApi {
    String serverName();

    /** 0 when the economy module is off. */
    double balance(UUID playerId);

    /** False when the economy module is off or the amount is not valid. */
    boolean deposit(UUID playerId, double amount);

    /** False when the economy module is off or the player cannot pay. */
    boolean withdraw(UUID playerId, double amount);

    String formatMoney(double amount);

    /** Key of the active rank of an online player, or an empty string. */
    String rank(UUID playerId);

    String rankPrefix(UUID playerId);

    /** May query the database: call it off the main thread. */
    boolean banned(UUID playerId);

    boolean muted(UUID playerId);

    /** Newest first. Queries the database: call it off the main thread. */
    List<PunishmentRecord> punishments(UUID playerId);

    /** Cached values of an online player; never null and never blocks. */
    PlayerStats stats(UUID playerId);
}
