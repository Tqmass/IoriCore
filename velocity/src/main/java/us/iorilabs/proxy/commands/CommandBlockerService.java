package us.iorilabs.proxy.commands;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import us.iorilabs.proxy.config.CommandWhitelistConfig;

public final class CommandBlockerService {

    private static final String LOGIN = "staffauth";

    private final CommandRegistry registry;
    private CommandWhitelistConfig config;

    public CommandBlockerService(CommandWhitelistConfig config, CommandRegistry registry) {
        this.config = config;
        this.registry = registry;
    }

    public void reload(CommandWhitelistConfig config) {
        this.config = config;
    }

    public boolean isBlocked(CommandSource source, String rootLabel) {
        if (source.hasPermission(config.bypassPermission())) return false;

        String root = normalizeRoot(rootLabel);
        if (root.isBlank()) return false;
        if (config.blockNamespaced() && namespaced(rootLabel)) return true;

        return !isAllowed(source::hasPermission, root);
    }

    public boolean isAllowed(Predicate<String> hasPermission, String root) {
        String normalized = normalizeRoot(root);
        boolean globallyBlocked = config.globalBlocked().contains(normalized);
        Optional<ProxyCommand> owned = registry.find(normalized);
        if (owned.filter(command -> LOGIN.equals(command.name())).isPresent()) return true;

        if (
            config.mode() == CommandBlockerMode.WHITELIST &&
            config.scope() == CommandWhitelistConfig.Scope.PROXY &&
            owned.isEmpty()
        ) {
            return !globallyBlocked;
        }

        boolean granted = listed(hasPermission, labelsOf(normalized, owned));

        return switch (config.mode()) {
            case WHITELIST -> granted && !globallyBlocked;
            case BLACKLIST -> granted || !globallyBlocked;
        };
    }

    public boolean isSuggested(CommandSource source, String rootLabel) {
        if (source.hasPermission(config.bypassPermission())) return true;

        String root = normalizeRoot(rootLabel);
        if (root.isBlank() || isBlocked(source, rootLabel)) return false;
        return !config.tabListedOnly() || listed(source::hasPermission, labelsOf(root, registry.find(root)));
    }

    private boolean listed(Predicate<String> hasPermission, Set<String> labels) {
        return config
            .groups()
            .stream()
            .filter(group -> group.everyone() || hasPermission.test(group.permission()))
            .anyMatch(group -> labels.stream().anyMatch(group::allows));
    }

    private static Set<String> labelsOf(String label, Optional<ProxyCommand> owned) {
        Set<String> labels = new LinkedHashSet<>();
        labels.add(label);
        owned.ifPresent(command -> labels.add(command.name().toLowerCase(Locale.ROOT)));
        return labels;
    }

    public static String normalizeRoot(String input) {
        String trimmed = firstWord(input);
        int colon = trimmed.indexOf(':');
        if (colon > 0 && colon < trimmed.length() - 1) {
            trimmed = trimmed.substring(colon + 1);
        }

        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static boolean namespaced(String input) {
        return firstWord(input).indexOf(':') > 0;
    }

    private static String firstWord(String input) {
        if (input == null || input.isBlank()) return "";

        String trimmed = input.trim();
        if (trimmed.startsWith("/")) trimmed = trimmed.substring(1);
        int space = trimmed.indexOf(' ');
        return space >= 0 ? trimmed.substring(0, space) : trimmed;
    }
}
