package us.iorilabs.bukkit.modules.commandfilter;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.menu.MenuColors;

@RequiredArgsConstructor
public final class CommandFilterListener implements Listener {

    private final IoriCorePlugin plugin;
    private final CommandFilterService filter;
    private final LegacyTabInterceptor legacyTab;

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!filter.blocked(player, event.getMessage())) return;

        event.setCancelled(true);
        for (String action : filter.actions(event.getMessage())) run(player, event.getMessage(), action);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        if (legacyTab != null) legacyTab.inject(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (legacyTab != null) legacyTab.eject(event.getPlayer());
    }

    void hide(Player player, Collection<String> commands) {
        commands.removeIf(command -> filter.hidden(player, command));
    }

    List<String> complete(CommandSender sender, String buffer, List<String> completions) {
        if (!(sender instanceof Player) || !buffer.startsWith("/")) return completions;
        if (buffer.indexOf(' ') >= 0) return filter.hidden(sender, buffer) ? List.of() : completions;
        return completions
            .stream()
            .filter(completion -> !filter.hidden(sender, completion))
            .toList();
    }

    private void run(Player player, String command, String action) {
        int split = action.indexOf(':');
        String type = (split < 0 ? action : action.substring(0, split)).trim().toUpperCase(Locale.ROOT);
        String value = split < 0 ? "" : action.substring(split + 1).trim();

        switch (type) {
            case "MESSAGE" -> player.sendMessage(
                value.isEmpty()
                    ? plugin.language().raw(player, "GENERAL.COMMAND-BLOCKED")
                    : MenuColors.title(player, value)
            );
            case "SOUND" -> plugin.sounds().play(player, value);
            case "TITLE" -> title(player, value);
            case "CONSOLE" -> Bukkit.dispatchCommand(
                Bukkit.getConsoleSender(),
                value.replace("{player}", player.getName()).replace("{command}", command)
            );
            default -> plugin.getLogger().warning("Command filter · unknown action: " + action);
        }
    }

    private void title(Player player, String value) {
        String[] parts = value.split(";", 5);
        if (parts.length < 5) {
            plugin.titles().send(player, MenuColors.title(player, value), "");
            return;
        }
        plugin
            .titles()
            .send(
                player,
                MenuColors.title(player, parts[3]),
                MenuColors.title(player, parts[4]),
                ticks(parts[0]),
                ticks(parts[1]),
                ticks(parts[2])
            );
    }

    private static int ticks(String raw) {
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException ex) {
            return 20;
        }
    }
}
