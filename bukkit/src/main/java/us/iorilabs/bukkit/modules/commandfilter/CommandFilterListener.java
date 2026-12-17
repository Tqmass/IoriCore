package us.iorilabs.bukkit.modules.commandfilter;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
public final class CommandFilterListener implements Listener {

    private final IoriCorePlugin plugin;
    private final CommandFilterService filter;

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!filter.blocked(event.getPlayer(), event.getMessage())) return;

        event.setCancelled(true);
        event.getPlayer().sendMessage(plugin.language().raw(event.getPlayer(), "GENERAL.COMMAND-BLOCKED"));
    }

    void hide(Player player, Collection<String> commands) {
        commands.removeIf(command -> filter.blocked(player, command));
    }

    List<String> complete(CommandSender sender, String buffer, List<String> completions) {
        if (!(sender instanceof Player) || !buffer.startsWith("/")) return completions;
        if (buffer.indexOf(' ') >= 0) return filter.blocked(sender, buffer) ? List.of() : completions;
        return completions
            .stream()
            .filter(completion -> !filter.blocked(sender, completion))
            .toList();
    }
}
