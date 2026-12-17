package us.iorilabs.proxy.commands;

import java.util.List;
import java.util.Optional;
import us.iorilabs.proxy.config.CommandWhitelistConfig;
import us.iorilabs.proxy.config.CommandsConfig;

public final class TabCompleteFilterService {

    private final CommandsConfig commands;
    private final CommandRegistry registry;
    private final CommandBlockerService blocker;
    private CommandWhitelistConfig whitelist;

    public TabCompleteFilterService(
        CommandWhitelistConfig whitelist,
        CommandsConfig commands,
        CommandRegistry registry,
        CommandBlockerService blocker
    ) {
        this.whitelist = whitelist;
        this.commands = commands;
        this.registry = registry;
        this.blocker = blocker;
    }

    public void reload(CommandWhitelistConfig whitelist) {
        this.whitelist = whitelist;
    }

    public boolean visible(CommandSource source, String label) {
        if (source.hasPermission(whitelist.bypassPermission())) return true;
        if (!blocker.isSuggested(source, label)) return false;
        return !whitelist.hideWithoutPermission() || mayUse(source, CommandBlockerService.normalizeRoot(label));
    }

    public List<String> filter(CommandSource source, String partial, List<String> suggestions) {
        if (suggestions == null || suggestions.isEmpty()) return List.of();

        String typed = partial == null ? "" : partial;
        if (!typed.startsWith("/")) return suggestions;
        if (typed.indexOf(' ') >= 0) return blocker.isBlocked(source, typed) ? List.of() : suggestions;

        return suggestions
            .stream()
            .filter(suggestion -> suggestion != null && visible(source, suggestion))
            .toList();
    }

    private boolean mayUse(CommandSource source, String root) {
        Optional<ProxyCommand> command = registry.find(root);
        if (command.isPresent()) return source.hasPermission(command.get().permission());

        String primary = commands.resolvePrimary(root);
        return primary == null || source.hasPermission(commands.permission(primary));
    }
}
