package us.iorilabs.proxy.bungee.impl.listener;

import java.util.ArrayList;
import java.util.List;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.TabCompleteEvent;
import net.md_5.bungee.api.event.TabCompleteResponseEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.bungee.BungeePlatform;
import us.iorilabs.proxy.bungee.command.BungeeCommandSource;

public final class BungeeTabCompleteListener implements Listener {

    private final IoriProxy core;
    private final BungeePlatform platform;

    public BungeeTabCompleteListener(IoriProxy core, BungeePlatform platform) {
        this.core = core;
        this.platform = platform;
    }

    @EventHandler
    public void onTabComplete(TabCompleteEvent event) {
        if (!enabled() || !(event.getSender() instanceof ProxiedPlayer player)) return;

        BungeeCommandSource source = new BungeeCommandSource(player, platform.audiences());
        String typed = event.getCursor();
        if (typed.startsWith("/") && typed.indexOf(' ') > 0 && core.commandBlocker().isBlocked(source, typed)) {
            event.setCancelled(true);
            return;
        }
        replace(event.getSuggestions(), core.tabCompleteFilter().filter(source, typed, event.getSuggestions()));
    }

    // ~ Respuesta del servidor en 1.8-1.12: si las sugerencias son comandos, se limpian igual que las del proxy.
    @EventHandler
    public void onServerResponse(TabCompleteResponseEvent event) {
        if (!enabled() || !(event.getReceiver() instanceof ProxiedPlayer player)) return;
        if (
            event
                .getSuggestions()
                .stream()
                .noneMatch(suggestion -> suggestion.startsWith("/"))
        ) return;

        BungeeCommandSource source = new BungeeCommandSource(player, platform.audiences());
        replace(event.getSuggestions(), core.tabCompleteFilter().filter(source, "/", event.getSuggestions()));
    }

    private boolean enabled() {
        return (
            core.tabCompleteFilter() != null &&
            core.commandBlocker() != null &&
            core.configs().settings().moduleEnabled("command_whitelist")
        );
    }

    private static void replace(List<String> suggestions, List<String> filtered) {
        List<String> kept = new ArrayList<>(filtered);
        suggestions.clear();
        suggestions.addAll(kept);
    }
}
