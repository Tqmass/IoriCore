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
        listener = new CommandFilterListener(plugin, CommandFilterService.load(plugin));
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        ModernTabHook.register(plugin, listener);
    }

    @Override
    public void disable() {
        if (listener != null) HandlerList.unregisterAll(listener);
        listener = null;
    }
}
