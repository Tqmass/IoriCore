package us.iorilabs.bukkit.modules.accountbrand;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;

// ~ El botón de bienvenida: cada jugador puede saludar una vez a quien acaba de entrar por primera vez.
@RequiredArgsConstructor
public final class WelcomeService {

    private final IoriCorePlugin plugin;
    private final long windowMillis;
    private final Map<UUID, Long> newcomers = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> greeters = new ConcurrentHashMap<>();

    public void arrived(Player newcomer) {
        newcomers.put(newcomer.getUniqueId(), System.currentTimeMillis());
        greeters.put(newcomer.getUniqueId(), ConcurrentHashMap.newKeySet());
    }

    public void forget(UUID playerId) {
        newcomers.remove(playerId);
        greeters.remove(playerId);
    }

    public String greet(Player greeter, Player newcomer) {
        if (newcomer == null || !newcomer.isOnline()) return "ACCOUNT-BRAND.WELCOME.EXPIRED";
        if (newcomer.getUniqueId().equals(greeter.getUniqueId())) return "ACCOUNT-BRAND.WELCOME.SELF";

        Long arrivedAt = newcomers.get(newcomer.getUniqueId());
        if (arrivedAt == null || System.currentTimeMillis() - arrivedAt > windowMillis) {
            forget(newcomer.getUniqueId());
            return "ACCOUNT-BRAND.WELCOME.EXPIRED";
        }
        Set<UUID> already = greeters.get(newcomer.getUniqueId());
        if (already == null || !already.add(greeter.getUniqueId())) return "ACCOUNT-BRAND.WELCOME.ALREADY";

        List<String> options = plugin
            .language()
            .list(greeter, "ACCOUNT-BRAND.WELCOME.MESSAGES", "player", newcomer.getName());
        if (options.isEmpty()) return null;
        greeter.chat(ChatColor.stripColor(options.get(ThreadLocalRandom.current().nextInt(options.size()))));
        return null;
    }
}
