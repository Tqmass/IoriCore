package us.iorilabs.bukkit.modules.disguise;

import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.commands.BukkitCommandBridge;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.ModuleToggle;
import us.iorilabs.bukkit.modules.disguise.command.CheckDisguiseCommand;
import us.iorilabs.bukkit.modules.disguise.command.DisguiseCommand;
import us.iorilabs.bukkit.modules.disguise.command.UndisguiseCommand;

@Getter
@Accessors(fluent = true)
public final class DisguiseModule implements CoreModule {

    private final IoriCorePlugin plugin;
    private DisguiseService service;
    private DisguiseListener listener;

    public DisguiseModule(IoriCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public ModuleId id() {
        return ModuleId.DISGUISE;
    }

    @Override
    public boolean enabled() {
        return ModuleToggle.enabled(plugin.settings(), ModuleId.DISGUISE);
    }

    @Override
    public void enable() {
        service = new DisguiseService(plugin);
        service.load();
        listener = new DisguiseListener(service);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        BukkitCommandBridge.register(plugin, new DisguiseCommand(plugin, this));
        BukkitCommandBridge.register(plugin, new UndisguiseCommand(plugin, this));
        BukkitCommandBridge.register(plugin, new CheckDisguiseCommand(plugin));
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (service != null) {
            service.shutdown();
            service = null;
        }
    }
}
