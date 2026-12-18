package us.iorilabs.bukkit.modules.economy;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.storage.StorageMode;

@Getter
@Accessors(fluent = true)
public final class EconomyService {

    private final IoriCorePlugin plugin;
    private final EconomyVaultBridge vault;
    private final EconomyYamlStore yaml;
    private final EconomySql sql;
    private final boolean useSql;
    private final boolean persist;
    private final double startingBalance;
    private final Map<UUID, Double> cache = new ConcurrentHashMap<>();
    private final DecimalFormat format;

    public EconomyService(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.persist = plugin.settings().getBoolean("PERSISTENCE.ECONOMY", true);
        this.startingBalance = plugin.settings().getDouble("ECONOMY.STARTING-BALANCE", 0.0D);
        this.useSql = StorageMode.sql(plugin.settings(), "ECONOMY.STORAGE", plugin.storage());
        this.vault = EconomyVaultBridge.tryHook(plugin.getLogger());
        this.yaml = new EconomyYamlStore(plugin.getDataFolder(), plugin.getLogger(), persist && !useSql);
        this.sql = new EconomySql(plugin.storage(), plugin.getLogger(), persist && useSql);

        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        this.format = new DecimalFormat("#,##0.##", symbols);
    }

    public boolean usingVault() {
        return vault != null && vault.available();
    }

    public double balance(UUID uuid) {
        if (uuid == null) return 0.0D;
        if (usingVault()) {
            double vaultBalance = vault.balance(uuid);
            if (vaultBalance > 0.0D || !cache.containsKey(uuid)) return vaultBalance;
        }
        return internalBalance(uuid);
    }

    private double internalBalance(UUID uuid) {
        Double cached = cache.get(uuid);
        if (cached != null) return cached;

        double loaded = useSql ? sql.load(uuid, startingBalance) : yaml.load(uuid, startingBalance);
        cache.put(uuid, loaded);
        return loaded;
    }

    public boolean deposit(UUID uuid, double amount) {
        if (uuid == null || amount <= 0.0D) return false;
        if (usingVault() && vault.deposit(uuid, amount)) return true;

        if (sql.usable(uuid)) {
            cache.merge(uuid, internalBalance(uuid) + amount, (old, ignored) -> old + amount);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> sql.add(uuid, amount, startingBalance));
            return true;
        }

        synchronized (cache) {
            return write(uuid, internalBalance(uuid) + amount);
        }
    }

    public boolean withdraw(UUID uuid, double amount) {
        if (uuid == null || amount <= 0.0D) return false;
        if (usingVault() && vault.withdraw(uuid, amount)) return true;
        if (sql.usable(uuid)) {
            boolean taken = sql.take(uuid, amount, startingBalance);
            cache.put(uuid, sql.load(uuid, startingBalance));
            return taken;
        }

        synchronized (cache) {
            if (internalBalance(uuid) < amount) return false;
            return write(uuid, internalBalance(uuid) - amount);
        }
    }

    public boolean set(UUID uuid, double amount) {
        if (uuid == null || amount < 0.0D) return false;
        if (usingVault() && vault.set(uuid, amount)) return true;
        return write(uuid, amount);
    }

    public boolean has(UUID uuid, double amount) {
        if (uuid == null) return false;
        if (amount <= 0.0D) return true;
        if (usingVault()) return vault.has(uuid, amount);
        return balance(uuid) >= amount;
    }

    public boolean pay(UUID from, UUID to, double amount) {
        if (from == null || to == null || amount <= 0.0D) return false;
        if (from.equals(to)) return false;
        if (!has(from, amount)) return false;
        if (!withdraw(from, amount)) return false;
        if (!deposit(to, amount)) {
            deposit(from, amount);
            return false;
        }
        return true;
    }

    public String format(double amount) {
        return number(amount) + " " + primaryName();
    }

    public String number(double amount) {
        synchronized (format) {
            return format.format(amount);
        }
    }

    public void reload(UUID uuid) {
        if (uuid == null || !useSql || usingVault()) return;
        cache.put(uuid, sql.load(uuid, startingBalance));
    }

    public void refreshOnline() {
        if (!useSql || usingVault()) return;
        List<UUID> online = new ArrayList<>();
        Bukkit.getOnlinePlayers().forEach(player -> online.add(player.getUniqueId()));
        if (online.isEmpty()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> cache.putAll(sql.loadAll(online)));
    }

    public String primaryName() {
        if (plugin.language() == null) return "Royal Coins";
        String lang = plugin.language().language();
        boolean english = lang != null && lang.toLowerCase(Locale.ROOT).startsWith("en");
        String path = english ? "ECONOMY.PRIMARY-NAME.EN" : "ECONOMY.PRIMARY-NAME.ES";
        String value = plugin.language().plainLang(lang, path);
        return value == null || value.isBlank() ? "Royal Coins" : value;
    }

    public void unload(UUID uuid) {
        if (uuid == null) return;
        cache.remove(uuid);
    }

    private boolean write(UUID uuid, double amount) {
        double safe = Math.max(0.0D, amount);
        cache.put(uuid, safe);
        if (!persist) return true;

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (useSql) sql.save(uuid, safe);
            else yaml.save(uuid, safe);
        });
        return true;
    }
}
