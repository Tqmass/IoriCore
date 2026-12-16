package us.iorilabs.bukkit.menu.anvil;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import us.iorilabs.bukkit.IoriCorePlugin;

final class ChatInput implements Listener {

    private static final long TIMEOUT_TICKS = 20L * 60L;
    private static final Set<String> CANCEL_WORDS = Set.of("cancel", "cancelar");
    private static final Map<UUID, ChatInput> ACTIVE = new ConcurrentHashMap<>();

    private final IoriCorePlugin plugin;
    private final UUID uuid;
    private final Consumer<String> onComplete;
    private final Runnable onCancel;
    private final AtomicBoolean done = new AtomicBoolean();

    private ChatInput(IoriCorePlugin plugin, UUID uuid, Consumer<String> onComplete, Runnable onCancel) {
        this.plugin = plugin;
        this.uuid = uuid;
        this.onComplete = onComplete;
        this.onCancel = onCancel;
    }

    static void open(
        IoriCorePlugin plugin,
        Player player,
        String title,
        Consumer<String> onComplete,
        Runnable onCancel
    ) {
        close(player);
        ChatInput input = new ChatInput(plugin, player.getUniqueId(), onComplete, onCancel);
        ACTIVE.put(player.getUniqueId(), input);
        Bukkit.getPluginManager().registerEvents(input, plugin);
        player.closeInventory();
        player.sendMessage(plugin.language().rawFor(player, "MENU-API.CHAT-INPUT", Map.of("title", title)));
        Bukkit.getScheduler().runTaskLater(plugin, () -> input.finish(null), TIMEOUT_TICKS);
    }

    static void close(Player player) {
        ChatInput input = ACTIVE.get(player.getUniqueId());
        if (input != null && input.done.compareAndSet(false, true)) input.unregister();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        if (!event.getPlayer().getUniqueId().equals(uuid)) return;
        event.setCancelled(true);

        String text = event.getMessage().trim();
        String result = CANCEL_WORDS.contains(text.toLowerCase(java.util.Locale.ROOT)) ? null : text;
        Bukkit.getScheduler().runTask(plugin, () -> finish(result));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getUniqueId().equals(uuid)) close(event.getPlayer());
    }

    private void finish(String text) {
        if (!done.compareAndSet(false, true)) return;
        unregister();
        if (text != null) onComplete.accept(text);
        else if (onCancel != null) onCancel.run();
    }

    private void unregister() {
        HandlerList.unregisterAll(this);
        ACTIVE.remove(uuid, this);
    }
}
