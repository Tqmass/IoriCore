package us.iorilabs.bukkit.punishment;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;

@RequiredArgsConstructor
public final class BanListener implements Listener {

    private final IoriCorePlugin plugin;
    private final PunishmentService punishments;

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        if (punishments == null) return;

        Optional<Punishment> ban = punishments
            .activeBan(event.getUniqueId())
            .or(() -> punishments.activeIpBan(event.getAddress().getHostAddress()));
        if (ban.isEmpty()) return;

        Punishment punishment = ban.get();
        CoreLanguage language = plugin.language();
        event.disallow(
            AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
            PunishmentNotice.screen(language, null, "PUNISHMENTS.BAN.SCREEN", punishment)
        );
    }
}
