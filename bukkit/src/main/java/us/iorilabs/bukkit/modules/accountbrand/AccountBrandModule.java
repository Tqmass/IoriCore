package us.iorilabs.bukkit.modules.accountbrand;

import java.util.function.BiConsumer;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.commands.BukkitCommandBridge;
import us.iorilabs.bukkit.modules.CoreModule;

@Getter
@Accessors(fluent = true)
public final class AccountBrandModule implements CoreModule {

    private final IoriCorePlugin plugin;
    private final boolean enabledFlag;
    private AccountBrandService service;
    private AccountBrandListener listener;
    private ClientBrandService brands;
    private BiConsumer<Player, PlayerProfilePayload> announcer;

    public AccountBrandModule(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.enabledFlag = plugin.settings().getBoolean("MODULES.ACCOUNT-BRAND", true);
    }

    @Override
    public ModuleId id() {
        return ModuleId.ACCOUNT_BRAND;
    }

    @Override
    public boolean enabled() {
        return enabledFlag;
    }

    @Override
    public void enable() {
        boolean geyser = plugin.settings().getBoolean("ACCOUNT-BRAND.HOOKS.GEYSER", true);
        boolean nLogin = plugin.settings().getBoolean("ACCOUNT-BRAND.HOOKS.NLOGIN", true);
        service = new AccountBrandService(plugin, geyser, nLogin);
        WelcomeService welcome = new WelcomeService(
            plugin,
            plugin.settings().getInt("ACCOUNT-BRAND.WELCOME-SECONDS", 300) * 1000L
        );
        brands = new ClientBrandService(plugin);
        brands.register();
        listener = new AccountBrandListener(plugin, service, welcome, brands);
        BukkitCommandBridge.register(plugin, new WelcomeCommand(plugin, welcome));
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        announcer = listener::announce;
        plugin.arrivals().subscribe(announcer);
    }

    @Override
    public void disable() {
        if (announcer != null && plugin.arrivals() != null) plugin.arrivals().unsubscribe(announcer);
        announcer = null;
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (brands != null) brands.unregister();
        brands = null;
        service = null;
    }
}
