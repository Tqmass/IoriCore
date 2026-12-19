package us.iorilabs.bukkit.modules.staffauth;

import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.api.redis.NetworkEventType;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.redis.CoreRedisEvent;
import us.iorilabs.bukkit.redis.CoreRedisService;

public final class StaffAuthEnforceService {

    private static final int LOCK_TICKS = 20 * 60 * 60 * 24;

    private final IoriCorePlugin plugin;
    private final String staffPermission;
    private final int graceTicks;
    private final boolean enforceWithoutProxy;
    private final boolean restrictOnDeny;
    private final boolean requireLocalLogin;
    private final Set<UUID> authenticated = ConcurrentHashMap.newKeySet();
    private final Set<UUID> restricted = ConcurrentHashMap.newKeySet();
    private final Set<UUID> proxyHeld = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> pendingTasks = new ConcurrentHashMap<>();
    private StaffRegService staffReg;

    public StaffAuthEnforceService(IoriCorePlugin plugin, String staffPermission, int graceTicks) {
        this.plugin = plugin;
        this.staffPermission =
            staffPermission == null || staffPermission.trim().isEmpty() ? "ioriproxy.staff" : staffPermission;
        this.graceTicks = graceTicks;
        this.enforceWithoutProxy = plugin.settings().getBoolean("STAFF-AUTH.ENFORCE-WITHOUT-PROXY", false);
        this.restrictOnDeny = plugin
            .settings()
            .getBoolean(
                "STAFF-AUTH.RESTRICT-ON-DENY",
                plugin.settings().getBoolean("STAFF-AUTH.RESTRICT-WHILE-PENDING", true)
            );
        this.requireLocalLogin = plugin.settings().getBoolean("STAFF-AUTH.REQUIRE-LOCAL-LOGIN", true);

        CoreRedisService redis = plugin.redis();
        if (redis != null) {
            redis.subscribe(NetworkEventType.STAFF_AUTH_SESSION, this::onSessionEvent);
        }
    }

    public void bindStaffReg(StaffRegService staffReg) {
        this.staffReg = staffReg;
        if (staffReg != null) staffReg.bindEnforce(this);
    }

    private void onSessionEvent(CoreRedisEvent event) {
        if (event == null || event.data() == null) return;

        JsonObject data = event.data();
        if (!data.has(NetworkEventKeys.UUID) || !data.has(NetworkEventKeys.APPROVED)) return;

        UUID uuid;
        try {
            uuid = UUID.fromString(data.get(NetworkEventKeys.UUID).getAsString());
        } catch (IllegalArgumentException | ClassCastException ex) {
            return;
        }

        boolean ok = data.get(NetworkEventKeys.APPROVED).getAsBoolean();
        if (ok && proxyHeld.contains(uuid)) return;
        Bukkit.getScheduler().runTask(plugin, () -> acceptSession(uuid, ok));
    }

    public void onJoin(Player player) {
        if (player == null) return;

        UUID uuid = player.getUniqueId();
        if (proxyHeld.contains(uuid)) {
            restrict(player, null);
            return;
        }
        if (!isStaffCandidate(player)) return;

        cancelPending(uuid);
        if (authenticated.contains(uuid) || (staffReg != null && staffReg.isLoggedIn(uuid))) {
            clearRestrict(player);
            return;
        }

        if (shouldRestrictLocal(uuid)) {
            scheduleRestrict(uuid, "STAFF-AUTH.RESTRICTED-LOCAL");
            return;
        }

        if (!enforceWithoutProxy) return;

        scheduleRestrict(uuid, "STAFF-AUTH.RESTRICTED");
    }

    public void onQuit(UUID uuid) {
        if (uuid == null) return;
        cancelPending(uuid);
        authenticated.remove(uuid);
        proxyHeld.remove(uuid);
        restricted.remove(uuid);
        StaffRegService reg = staffReg;
        if (reg != null) reg.onQuit(uuid);
    }

    public void acceptProxySession(UUID uuid, boolean ok) {
        if (uuid == null) return;
        if (ok) {
            proxyHeld.remove(uuid);
            acceptSession(uuid, true);
            return;
        }
        cancelPending(uuid);
        proxyHeld.add(uuid);
        authenticated.remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) restrict(player, null);
    }

    public void acceptSession(UUID uuid, boolean ok) {
        if (uuid == null) return;
        cancelPending(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (ok) {
            authenticated.add(uuid);
            if (player != null && player.isOnline()) clearRestrict(player);
            return;
        }
        authenticated.remove(uuid);
        if (!restrictOnDeny) return;
        if (player != null && player.isOnline()) restrict(player, "STAFF-AUTH.RESTRICTED");
    }

    public void acceptLocalLogin(UUID uuid) {
        if (uuid == null || proxyHeld.contains(uuid)) return;
        cancelPending(uuid);
        authenticated.add(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) clearRestrict(player);
    }

    public boolean isRestricted(UUID uuid) {
        return uuid != null && restricted.contains(uuid);
    }

    public void remind(Player player) {
        plugin.language().list(player, "STAFF-AUTH.RESTRICTED").forEach(player::sendMessage);
    }

    public void clearAll() {
        for (Integer taskId : pendingTasks.values()) {
            if (taskId != null) Bukkit.getScheduler().cancelTask(taskId);
        }
        pendingTasks.clear();
        for (UUID uuid : Set.copyOf(restricted)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) clearRestrict(player);
        }
        restricted.clear();
        proxyHeld.clear();
        authenticated.clear();
    }

    private boolean shouldRestrictLocal(UUID uuid) {
        if (!requireLocalLogin || staffReg == null) return false;
        return staffReg.isRegistered(uuid) && !staffReg.isLoggedIn(uuid);
    }

    private void scheduleRestrict(UUID uuid, String messageKey) {
        int taskId = Bukkit.getScheduler().scheduleSyncDelayedTask(
            plugin,
            () -> {
                pendingTasks.remove(uuid);
                Player online = Bukkit.getPlayer(uuid);
                if (online == null || !online.isOnline()) return;
                if (authenticated.contains(uuid) || (staffReg != null && staffReg.isLoggedIn(uuid))) {
                    clearRestrict(online);
                    return;
                }
                if (shouldRestrictLocal(uuid) || enforceWithoutProxy) {
                    restrict(online, messageKey);
                }
            },
            graceTicks
        );
        pendingTasks.put(uuid, taskId);
    }

    private boolean isStaffCandidate(Player player) {
        if (player.hasPermission(staffPermission)) return true;
        return player.hasPermission("ioricore.staff");
    }

    private void restrict(Player player, String messageKey) {
        restricted.add(player.getUniqueId());
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, LOCK_TICKS, 1));
        // ~ Salto con amplificador 200 = no despega del suelo.
        player.addPotionEffect(new PotionEffect(effect("JUMP", "JUMP_BOOST"), LOCK_TICKS, 200, true, false), true);
        player.addPotionEffect(new PotionEffect(effect("SLOW", "SLOWNESS"), LOCK_TICKS, 7, true, false), true);
        player.setSprinting(false);
        player.closeInventory();
        player.setWalkSpeed(0.0f);
        player.setFlySpeed(0.0f);
        if (messageKey == null) return;
        Map<String, String> ph = Collections.singletonMap("player", player.getName());
        for (String line : plugin.language().list(messageKey, ph)) {
            player.sendMessage(line);
        }
    }

    private void clearRestrict(Player player) {
        if (!restricted.remove(player.getUniqueId())) return;
        player.removePotionEffect(PotionEffectType.BLINDNESS);
        player.removePotionEffect(effect("JUMP", "JUMP_BOOST"));
        player.removePotionEffect(effect("SLOW", "SLOWNESS"));
        player.setWalkSpeed(0.2f);
        player.setFlySpeed(0.1f);
    }

    // ~ Estos dos efectos cambiaron de nombre en 1.20.5.
    private static PotionEffectType effect(String legacy, String modern) {
        PotionEffectType type = PotionEffectType.getByName(legacy);
        return type != null ? type : PotionEffectType.getByName(modern);
    }

    private void cancelPending(UUID uuid) {
        Integer taskId = pendingTasks.remove(uuid);
        if (taskId != null) Bukkit.getScheduler().cancelTask(taskId);
    }
}
