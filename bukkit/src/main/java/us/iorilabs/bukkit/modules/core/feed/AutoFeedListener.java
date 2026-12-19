package us.iorilabs.bukkit.modules.core.feed;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class AutoFeedListener implements Listener {

    public static final String PERMISSION = "ioricore.essentials.autofeed";

    private static final int FULL = 20;

    private final Set<UUID> fed = ConcurrentHashMap.newKeySet();

    public boolean toggle(Player player) {
        if (fed.remove(player.getUniqueId())) return false;
        fed.add(player.getUniqueId());
        player.setFoodLevel(FULL);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!fed.contains(player.getUniqueId())) return;
        if (event.getFoodLevel() < player.getFoodLevel()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        fed.remove(event.getPlayer().getUniqueId());
    }
}
