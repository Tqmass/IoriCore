package us.iorilabs.bukkit.modules.chatfilter;

import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.ModuleToggle;

@RequiredArgsConstructor
public final class ChatFilterModule implements CoreModule {

    private final IoriCorePlugin plugin;
    private ChatFilterService service;
    private ChatFilterListener listener;

    public static String filterPrivate(IoriCorePlugin plugin, Player player, String message) {
        ChatFilterModule module = plugin.modules().get(ModuleId.CHAT_FILTER);
        return module == null || module.service == null ? message : module.service.filterPrivate(player, message);
    }

    @Override
    public ModuleId id() {
        return ModuleId.CHAT_FILTER;
    }

    @Override
    public boolean enabled() {
        return ModuleToggle.enabled(plugin.settings(), id());
    }

    @Override
    public void enable() {
        service = new ChatFilterService(plugin);
        listener = new ChatFilterListener(service);
        Bukkit.getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) HandlerList.unregisterAll(listener);
        listener = null;
        service = null;
    }
}
