package us.iorilabs.bukkit.modules.core.chat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.modules.chatformat.ChatText;

@RequiredArgsConstructor
public final class SocialSpyService {

    public static final String PERMISSION = "ioricore.essentials.socialspy";

    private final Set<UUID> spies = ConcurrentHashMap.newKeySet();
    private final CoreLanguage language;

    public boolean toggle(UUID id) {
        if (spies.remove(id)) return false;
        spies.add(id);
        return true;
    }

    public void forget(UUID id) {
        spies.remove(id);
    }

    public void relay(Player from, Player to, String text) {
        if (spies.isEmpty()) return;
        for (UUID id : spies) {
            if (id.equals(from.getUniqueId()) || id.equals(to.getUniqueId())) continue;
            Player spy = Bukkit.getPlayer(id);
            if (spy == null || !allowed(spy)) continue;
            String line = language.raw(
                spy,
                "ESSENTIALS.SOCIALSPY.FORMAT",
                Map.of("from", from.getName(), "to", to.getName(), "message", ChatText.SLOT)
            );
            spy.sendMessage(ChatText.inject(line, text));
        }
    }

    private boolean allowed(Player spy) {
        return spy.hasPermission(PERMISSION) || spy.hasPermission("ioricore.admin");
    }
}
