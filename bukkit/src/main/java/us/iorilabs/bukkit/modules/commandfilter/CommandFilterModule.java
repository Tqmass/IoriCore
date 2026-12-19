package us.iorilabs.bukkit.modules.commandfilter;

import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.ModuleToggle;

@RequiredArgsConstructor
public final class CommandFilterModule implements CoreModule {

    private final IoriCorePlugin plugin;
    private CommandFilterListener listener;
    private LegacyTabInterceptor legacyTab;

    @Override
    public ModuleId id() {
        return ModuleId.COMMAND_FILTER;
    }

    @Override
    public boolean enabled() {
        return ModuleToggle.enabled(plugin.settings(), id());
    }

    @Override
    public void enable() {
        CommandFilterService filter = CommandFilterService.load(plugin);
        legacyTab = LegacyTabInterceptor.needed() ? new LegacyTabInterceptor(filter) : null;
        listener = new CommandFilterListener(plugin, filter, legacyTab);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        ModernTabHook.register(plugin, listener);
        if (legacyTab != null) legacyTab.injectOnline();
    }

    @Override
    public void disable() {
        if (listener != null) HandlerList.unregisterAll(listener);
        listener = null;
        if (legacyTab != null) legacyTab.ejectOnline();
        legacyTab = null;
    }
}
