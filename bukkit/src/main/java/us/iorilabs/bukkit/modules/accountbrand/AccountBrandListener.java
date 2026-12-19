package us.iorilabs.bukkit.modules.accountbrand;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.accountbrand.enums.AccountKind;
import us.iorilabs.bukkit.modules.customjoins.CustomJoinsModule;
import us.iorilabs.bukkit.modules.customjoins.CustomJoinsService;
import us.iorilabs.bukkit.profile.ArrivalService;
import us.iorilabs.bukkit.util.ClickableLine;

public final class AccountBrandListener implements Listener {

    private static final String NO_BUTTON = "{no-welcome-button}";
    private static final long BRAND_WAIT_TICKS = 20L;

    private final IoriCorePlugin plugin;
    private final AccountBrandService service;
    private final WelcomeService welcome;
    private final ClientBrandService brands;
    private final String staffPermission;
    private final String seePermission;
    private final boolean everyone;
    private final boolean firstJoins;

    public AccountBrandListener(
        IoriCorePlugin plugin,
        AccountBrandService service,
        WelcomeService welcome,
        ClientBrandService brands
    ) {
        this.brands = brands;
        this.plugin = plugin;
        this.service = service;
        this.welcome = welcome;
        this.everyone = "ALL".equalsIgnoreCase(plugin.settings().getString("ACCOUNT-BRAND.AUDIENCE", "ALL"));
        this.firstJoins = plugin.settings().getBoolean("ACCOUNT-BRAND.FIRST-JOIN", true);
        FileConfiguration permissions = plugin.permissions();
        this.staffPermission = firstNonBlank(
            permissions == null ? null : permissions.getString("ACCOUNT-BRAND.STAFF"),
            plugin.settings().getString("ACCOUNT-BRAND.STAFF-PERMISSION", "ioricore.staff")
        );
        this.seePermission = firstNonBlank(
            permissions == null ? null : permissions.getString("ACCOUNT-BRAND.SEE"),
            plugin.settings().getString("ACCOUNT-BRAND.SEE-PERMISSION", "ioricore.join.brand")
        );
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoinSuppress(PlayerJoinEvent event) {
        event.setJoinMessage(null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        welcome.forget(event.getPlayer().getUniqueId());
        brands.forget(event.getPlayer().getUniqueId());
    }

    // ~ El cliente dice cuál es un instante después de entrar: se le espera un segundo antes de anunciarlo.
    public void announce(Player player, PlayerProfilePayload profile) {
        if (!profile.networkJoin() || !player.isOnline()) return;
        if (brands.known(player)) announceNow(player, profile);
        else Bukkit.getScheduler().runTaskLater(plugin, () -> announceNow(player, profile), BRAND_WAIT_TICKS);
    }

    private void announceNow(Player player, PlayerProfilePayload profile) {
        if (!player.isOnline()) return;

        boolean first = ArrivalService.firstJoin(profile);
        boolean discreet = isStaff(player) || (!first && vipJoin(player));
        AccountKind kind = service.resolveKind(player);
        boolean celebrated = first && firstJoins && !isStaff(player);
        if (celebrated) welcome.arrived(player);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Map<String, String> values = placeholders(viewer, player, profile, kind);
            if (celebrated) {
                sendFirstJoin(viewer, player, values);
            } else if (everyone && !discreet && !canSee(viewer)) {
                viewer.sendMessage(plugin.language().raw(viewer, "ACCOUNT-BRAND.JOIN", values));
            }
            if (canSee(viewer)) {
                viewer.sendMessage(plugin.language().raw(viewer, "ACCOUNT-BRAND.STAFF-BRAND", values));
                viewer.sendMessage(plugin.language().raw(viewer, "ACCOUNT-BRAND.STAFF-ACCOUNT", values));
            }
        }
    }

    private void sendFirstJoin(Player viewer, Player newcomer, Map<String, String> values) {
        boolean self = viewer.getUniqueId().equals(newcomer.getUniqueId());
        String button = self ? "" : plugin.language().raw(viewer, "ACCOUNT-BRAND.WELCOME.BUTTON", values);
        String hover = plugin.language().raw(viewer, "ACCOUNT-BRAND.WELCOME.HOVER", values);
        // ~ the newcomer has no one to greet: the button line is dropped instead of left empty
        values.put("welcome", self ? NO_BUTTON : button);
        for (String line : plugin.language().list(viewer, "ACCOUNT-BRAND.FIRST-JOIN", values)) {
            if (self && line.contains(NO_BUTTON)) continue;
            // ~ no button in the template: the whole line is the button
            String target = !self && !line.contains(button) ? line : button;
            ClickableLine.send(viewer, line, self ? "" : target, "/welcome " + newcomer.getName(), hover);
        }
    }

    private Map<String, String> placeholders(
        Player viewer,
        Player player,
        PlayerProfilePayload profile,
        AccountKind kind
    ) {
        Map<String, String> values = new HashMap<>();
        values.put("player", player.getName());
        String client = brands.display(player);
        values.put("client", client == null ? plugin.language().plain(viewer, "ACCOUNT-BRAND.UNKNOWN-CLIENT") : client);
        values.put("account", plugin.language().plain(viewer, kind.messageKey()));
        values.put("device", profile.device().isEmpty() ? "Java" : profile.device());
        String country = ArrivalService.countryName(profile, plugin.language().languageOf(viewer));
        values.put(
            "country",
            "?".equals(country) ? plugin.language().plain(viewer, "ACCOUNT-BRAND.UNKNOWN-COUNTRY") : country
        );
        values.put("joins", String.valueOf(profile.joins()));
        values.put("join_number", String.valueOf(profile.joinNumber()));
        return values;
    }

    private boolean vipJoin(Player player) {
        CoreModule module = plugin.modules() == null ? null : plugin.modules().get(ModuleId.CUSTOM_JOINS);
        if (!(module instanceof CustomJoinsModule custom) || !custom.enabled()) return false;
        CustomJoinsService joins = custom.service();
        return joins != null && joins.matchJoin(player) != null;
    }

    private boolean isStaff(Player player) {
        if (player == null) return false;
        if (player.hasPermission("ioricore.admin")) return true;
        return staffPermission != null && !staffPermission.isEmpty() && player.hasPermission(staffPermission);
    }

    private boolean canSee(Player staff) {
        if (staff.hasPermission("ioricore.admin")) return true;
        if (seePermission != null && !seePermission.isEmpty() && staff.hasPermission(seePermission)) return true;
        return staffPermission != null && !staffPermission.isEmpty() && staff.hasPermission(staffPermission);
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) return primary.trim();
        return fallback == null ? "" : fallback.trim();
    }
}
