package us.iorilabs.bukkit.modules.disguise;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

@RequiredArgsConstructor
final class DisguiseListener implements Listener {

    private final DisguiseService service;

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        service.handleJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        service.handleQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        String message = event.getDeathMessage();
        if (message == null || !Disguises.any()) return;
        message = masked(message, event.getEntity());
        Player killer = event.getEntity().getKiller();
        if (killer != null) message = masked(message, killer);
        event.setDeathMessage(message);
    }

    private String masked(String message, Player player) {
        return Disguises.active(player.getUniqueId())
            ? message.replace(player.getName(), Disguises.name(player))
            : message;
    }
}
