package us.iorilabs.bukkit.modules.core.chat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.bukkit.entity.Player;

@Accessors(fluent = true)
public final class ChatControlService {

    public static final String BYPASS = "ioricore.chat.bypass";

    private final Map<UUID, Long> lastMessage = new ConcurrentHashMap<>();

    @Getter
    @Setter
    private volatile boolean muted;

    @Getter
    private volatile int slowSeconds;

    public void slowSeconds(int seconds) {
        slowSeconds = Math.max(0, seconds);
        lastMessage.clear();
    }

    public boolean bypasses(Player player) {
        return player.hasPermission(BYPASS) || player.hasPermission("ioricore.admin");
    }

    // ~ Segundos que le faltan para volver a escribir; 0 = puede hablar (y se apunta la hora).
    public long claim(UUID id) {
        int slow = slowSeconds;
        if (slow <= 0) return 0;
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(id);
        if (last != null) {
            long left = slow * 1000L - (now - last);
            if (left > 0) return (left + 999) / 1000;
        }
        lastMessage.put(id, now);
        return 0;
    }

    public void forget(UUID id) {
        lastMessage.remove(id);
    }
}
