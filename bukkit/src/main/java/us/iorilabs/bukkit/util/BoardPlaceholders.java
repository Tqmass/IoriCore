package us.iorilabs.bukkit.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.api.hook.LuckPermsHook;
import us.iorilabs.api.hook.VaultHook;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.api.player.PlayerStats;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.core.vanish.VanishVisibility;
import us.iorilabs.bukkit.modules.economy.EconomyModule;
import us.iorilabs.bukkit.modules.economy.EconomyService;
import us.iorilabs.bukkit.profile.ArrivalService;
import us.iorilabs.bukkit.ranks.RankDisplay;
import us.iorilabs.bukkit.ranks.RankService;
import us.iorilabs.bukkit.ranks.RanksModule;

public final class BoardPlaceholders {

    private BoardPlaceholders() {}

    public static Map<String, String> of(IoriCorePlugin plugin, Player player) {
        Map<String, String> map = new HashMap<>();
        if (player == null) return map;

        map.put("player", player.getName());
        map.put("online", String.valueOf(VanishVisibility.visibleOnlineCount(plugin, player)));
        map.put("max", String.valueOf(Bukkit.getMaxPlayers()));
        String server = plugin == null ? "lobby" : plugin.settings().getString("SETTINGS.SERVER-NAME", "lobby");
        map.put("server", server);
        map.put(
            "brand",
            plugin == null ? "Royal Network" : plugin.settings().getString("BRANDING.BRAND", "Royal Network")
        );
        map.put("promo", plugin == null ? "" : plugin.settings().getString("BRANDING.PROMO", ""));
        String modeKey = "BRANDING.MODES." + server.toUpperCase(Locale.ROOT).replace('.', '-');
        map.put("mode", plugin == null ? "Lobby" : plugin.settings().getString(modeKey, modeFromName(server)));
        map.put("ping", String.valueOf(safePing(player)));
        map.put("world", player.getWorld() == null ? "?" : player.getWorld().getName());
        map.put("time", new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()));

        RankDisplay display = rankDisplay(plugin, player);
        String prefix =
            display != null && display.prefix() != null && !display.prefix().isEmpty()
                ? display.prefix()
                : resolveFallbackPrefix(plugin, player);
        String suffix = display != null && display.suffix() != null ? display.suffix() : "";
        String rankName = display != null && display.display() != null ? display.display() : "";
        String color = display != null && display.color() != null ? display.color() : "";
        String weight = display == null ? "0" : String.valueOf(display.weight());

        map.put("rank", rankName);
        map.put("vault_prefix", prefix);
        map.put("vault-prefix", prefix);
        map.put("rank_prefix", prefix);
        map.put("rank_suffix", suffix);
        map.put("rank_display", rankName);
        map.put("rank_color", color);
        map.put("rank_weight", weight);

        PlayerStats stats =
            plugin == null || plugin.stats() == null ? PlayerStats.EMPTY : plugin.stats().get(player.getUniqueId());
        map.put("friends", String.valueOf(stats.friends()));
        map.put("kills", String.valueOf(stats.kills()));
        map.put("deaths", String.valueOf(stats.deaths()));
        map.put("playtime", playtime(stats.playtimeMillis()));
        map.put("playtime_raw", String.valueOf(stats.playtimeMillis() / 1000L));
        map.put("first_join", date(stats.firstJoin()));
        map.put("last_join", date(stats.lastJoin()));
        map.put("first_connection", date(stats.firstJoin()));

        PlayerProfilePayload profile =
            plugin == null || plugin.arrivals() == null ? null : plugin.arrivals().get(player.getUniqueId());
        map.put(
            "country",
            ArrivalService.countryName(profile, plugin == null ? "es" : plugin.language().languageOf(player))
        );
        map.put("joins", profile == null ? "0" : String.valueOf(profile.joins()));
        map.put("join_number", profile == null ? "0" : String.valueOf(profile.joinNumber()));

        EconomySnapshot economy = economySnapshot(plugin, player);
        map.put("coins", economy.amount);
        map.put("balance", economy.formatted);
        map.put("balance_raw", economy.raw);
        map.put("gems", economy.gems);
        map.put("credits", economy.credits);
        return map;
    }

    private static String playtime(long millis) {
        long minutes = millis / 60_000L;
        long hours = minutes / 60L;
        if (hours >= 24L) return hours / 24L + "d " + (hours % 24L) + "h";
        return hours > 0L ? hours + "h " + (minutes % 60L) + "m" : minutes + "m";
    }

    private static String date(long millis) {
        return millis <= 0L ? "-" : new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(new Date(millis));
    }

    private static EconomySnapshot economySnapshot(IoriCorePlugin plugin, Player player) {
        if (plugin == null || player == null || plugin.modules() == null) {
            return EconomySnapshot.empty();
        }
        CoreModule module = plugin.modules().get(ModuleId.ECONOMY);
        if (!(module instanceof EconomyModule) || !module.enabled()) return EconomySnapshot.empty();
        EconomyService economy = ((EconomyModule) module).service();
        if (economy == null) return EconomySnapshot.empty();
        double amount = economy.balance(player.getUniqueId());
        return new EconomySnapshot(economy.format(amount), economy.number(amount), formatRaw(amount), "0", "0");
    }

    public static String modeFromName(String server) {
        String name = server.replaceAll("[-_.]?\\d+$", "").replace('-', ' ').replace('_', ' ').trim();
        if (name.isEmpty()) return server;
        if (name.length() <= 3) return name.toUpperCase(Locale.ROOT);
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    private static String formatRaw(double amount) {
        if (amount == (long) amount) return String.valueOf((long) amount);
        return String.valueOf(amount);
    }

    private static RankDisplay rankDisplay(IoriCorePlugin plugin, Player player) {
        if (plugin == null || plugin.modules() == null || player == null) return null;
        CoreModule module = plugin.modules().get(ModuleId.RANKS);
        if (!(module instanceof RanksModule) || !module.enabled()) return null;
        RankService ranks = ((RanksModule) module).ranks();
        return ranks == null ? null : ranks.display(player);
    }

    private static String resolveFallbackPrefix(IoriCorePlugin plugin, Player player) {
        if (plugin == null || player == null) return "";
        VaultHook vault = plugin.vaultHook();
        if (vault != null && vault.available()) {
            String prefix = vault.prefix(player.getUniqueId());
            if (prefix != null && !prefix.isEmpty()) return prefix;
        }
        LuckPermsHook luckPerms = plugin.luckPermsHook();
        if (luckPerms != null && luckPerms.available()) {
            String prefix = luckPerms.prefix(player.getUniqueId());
            if (prefix != null) return prefix;
        }
        return "";
    }

    private static int safePing(Player player) {
        try {
            Object ping = player.getClass().getMethod("getPing").invoke(player);
            if (ping instanceof Integer) return (Integer) ping;
        } catch (ReflectiveOperationException ignored) {}
        try {
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            return handle.getClass().getField("ping").getInt(handle);
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            return 0;
        }
    }

    private static final class EconomySnapshot {

        private final String formatted;
        private final String amount;
        private final String raw;
        private final String gems;
        private final String credits;

        private EconomySnapshot(String formatted, String amount, String raw, String gems, String credits) {
            this.formatted = formatted;
            this.amount = amount;
            this.raw = raw;
            this.gems = gems;
            this.credits = credits;
        }

        private static EconomySnapshot empty() {
            return new EconomySnapshot("0", "0", "0", "0", "0");
        }
    }
}
