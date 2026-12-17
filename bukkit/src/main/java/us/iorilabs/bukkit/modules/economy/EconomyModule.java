package us.iorilabs.bukkit.modules.economy;

import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.scheduler.BukkitTask;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.commands.BukkitCommandBridge;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.economy.command.BalanceCommand;
import us.iorilabs.bukkit.modules.economy.command.EcoCommand;
import us.iorilabs.bukkit.modules.economy.command.PayCommand;

@Getter
@Accessors(fluent = true)
public final class EconomyModule implements CoreModule {

    private static final long REFRESH_TICKS = 100L;

    private final IoriCorePlugin plugin;
    private final boolean enabledFlag;
    private EconomyService service;
    private EconomyListener listener;
    private BukkitTask refreshTask;

    public EconomyModule(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.enabledFlag = plugin.settings().getBoolean("MODULES.ECONOMY", false);
    }

    @Override
    public ModuleId id() {
        return ModuleId.ECONOMY;
    }

    @Override
    public boolean enabled() {
        return enabledFlag;
    }

    @Override
    public void enable() {
        service = new EconomyService(plugin);
        listener = new EconomyListener(service);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, service::refreshOnline, REFRESH_TICKS, REFRESH_TICKS);
        BukkitCommandBridge.register(plugin, new BalanceCommand(plugin, service));
        BukkitCommandBridge.register(plugin, new PayCommand(plugin, service));
        BukkitCommandBridge.register(plugin, new EcoCommand(plugin, service));
    }

    @Override
    public void disable() {
        if (refreshTask != null) refreshTask.cancel();
        if (listener != null) HandlerList.unregisterAll(listener);
        refreshTask = null;
        listener = null;
        service = null;
    }
}
