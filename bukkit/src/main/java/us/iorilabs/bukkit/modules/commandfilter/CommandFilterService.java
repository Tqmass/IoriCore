package us.iorilabs.bukkit.modules.commandfilter;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.bukkit.command.CommandSender;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
public final class CommandFilterService {

    private final Set<String> blocked;
    private final boolean blockNamespaced;
    private final String bypass;

    public static CommandFilterService load(IoriCorePlugin plugin) {
        Set<String> blocked = plugin
            .settings()
            .getStringList("COMMAND-FILTER.BLOCKED")
            .stream()
            .map(CommandFilterService::root)
            .collect(Collectors.toSet());
        return new CommandFilterService(
            blocked,
            plugin.settings().getBoolean("COMMAND-FILTER.BLOCK-NAMESPACED", true),
            plugin.permissions().getString("COMMAND-FILTER.BYPASS", "ioricore.commandfilter.bypass")
        );
    }

    public boolean blocked(CommandSender sender, String input) {
        if (sender.hasPermission(bypass)) return false;

        String label = root(input);
        int colon = label.indexOf(':');
        if (colon < 0) return blocked.contains(label);
        return blockNamespaced || blocked.contains(label.substring(colon + 1));
    }

    private static String root(String input) {
        String text = input == null ? "" : input.trim();
        if (text.startsWith("/")) text = text.substring(1);
        return text.split(" ", 2)[0].toLowerCase(Locale.ROOT);
    }
}
