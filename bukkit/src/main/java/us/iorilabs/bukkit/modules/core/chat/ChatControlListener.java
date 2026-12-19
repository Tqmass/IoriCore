package us.iorilabs.bukkit.modules.core.chat;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import us.iorilabs.bukkit.language.CoreLanguage;

@RequiredArgsConstructor
public final class ChatControlListener implements Listener {

    private final ChatControlService service;
    private final SocialSpyService spy;
    private final CoreLanguage language;

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (service.bypasses(player)) return;
        if (service.muted()) {
            event.setCancelled(true);
            player.sendMessage(language.raw(player, "CHAT-CONTROL.MUTED"));
            return;
        }
        long wait = service.claim(player.getUniqueId());
        if (wait <= 0) return;
        event.setCancelled(true);
        player.sendMessage(language.raw(player, "CHAT-CONTROL.SLOW-WAIT", "seconds", String.valueOf(wait)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer().getUniqueId());
        spy.forget(event.getPlayer().getUniqueId());
    }
}
