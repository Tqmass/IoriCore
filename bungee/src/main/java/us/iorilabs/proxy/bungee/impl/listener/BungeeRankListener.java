package us.iorilabs.proxy.bungee.impl.listener;

import lombok.RequiredArgsConstructor;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.LoginEvent;
import net.md_5.bungee.api.event.PermissionCheckEvent;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.event.EventHandler;
import net.md_5.bungee.event.EventPriority;
import us.iorilabs.proxy.ranks.NetworkRankService;

@RequiredArgsConstructor
public final class BungeeRankListener implements Listener {

    private final Plugin plugin;
    private final ProxyServer proxy;
    private final NetworkRankService ranks;

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(LoginEvent event) {
        if (event.isCancelled() || event.getConnection().getUniqueId() == null) return;

        event.registerIntent(plugin);
        proxy.getScheduler().runAsync(plugin, () -> {
            try {
                ranks.load(event.getConnection().getUniqueId());
            } finally {
                event.completeIntent(plugin);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPermission(PermissionCheckEvent event) {
        if (event.hasPermission() || !(event.getSender() instanceof ProxiedPlayer)) return;
        ProxiedPlayer player = (ProxiedPlayer) event.getSender();
        ranks.permission(player.getUniqueId(), event.getPermission()).ifPresent(event::setHasPermission);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDisconnect(PlayerDisconnectEvent event) {
        ranks.forget(event.getPlayer().getUniqueId());
    }
}
