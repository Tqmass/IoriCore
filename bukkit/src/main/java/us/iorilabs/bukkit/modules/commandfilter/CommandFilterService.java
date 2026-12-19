package us.iorilabs.bukkit.modules.commandfilter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.util.DisplayYaml;

public final class CommandFilterService {

    private static final String FILE = "command-filter.yml";
    private static final String DEFAULT_GROUP = "default";

    private final boolean whitelist;
    private final boolean blockColon;
    private final boolean opsBypass;
    private final boolean tabGroups;
    private final Set<String> commands;
    private final List<TabGroup> groups;
    private final List<String> defaultActions;
    private final Map<String, List<String>> customActions;
    private final String bypass;
    private final String groupPermission;

    private CommandFilterService(IoriCorePlugin plugin, FileConfiguration yaml) {
        whitelist = "WHITELIST".equalsIgnoreCase(yaml.getString("SETTINGS.MODE", "BLACKLIST"));
        blockColon = yaml.getBoolean("SETTINGS.BLOCK-COLON-COMMANDS", true);
        opsBypass = yaml.getBoolean("SETTINGS.OPS-BYPASS", true);
        tabGroups = "GROUPS".equalsIgnoreCase(yaml.getString("TAB.MODE", "HIDE"));
        commands = labels(yaml.getStringList("COMMANDS"));
        groups = groups(yaml.getConfigurationSection("TAB.GROUPS"));
        defaultActions = yaml.getStringList("ACTIONS.DEFAULT");
        customActions = customActions(yaml.getConfigurationSection("ACTIONS.CUSTOM"));
        bypass = plugin.permissions().getString("COMMAND-FILTER.BYPASS", "ioricore.commandfilter.bypass");
        groupPermission = plugin.permissions().getString("COMMAND-FILTER.TAB-GROUP", "ioricore.commandfilter.tab");
    }

    public static CommandFilterService load(IoriCorePlugin plugin) {
        return new CommandFilterService(plugin, DisplayYaml.load(plugin, FILE));
    }

    public boolean blocked(CommandSender sender, String input) {
        return !bypass(sender) && blocked(root(input));
    }

    public boolean hidden(CommandSender sender, String input) {
        if (bypass(sender)) return false;

        String label = root(input);
        if (blocked(label)) return true;
        return tabGroups && !visible(sender).contains(label);
    }

    public List<String> actions(String input) {
        String label = bare(root(input));
        return customActions.getOrDefault(label, defaultActions);
    }

    private boolean bypass(CommandSender sender) {
        if (!(sender instanceof Player)) return true;
        if (sender.isOp() && !opsBypass) return sender.isPermissionSet(bypass) && sender.hasPermission(bypass);
        return sender.hasPermission(bypass);
    }

    private boolean blocked(String label) {
        boolean namespaced = label.indexOf(':') >= 0;
        if (namespaced && blockColon) return true;

        boolean listed = commands.contains(label) || commands.contains(bare(label));
        return whitelist != listed;
    }

    private Set<String> visible(CommandSender sender) {
        for (TabGroup group : groups) {
            if (group.id().equals(DEFAULT_GROUP) || sender.hasPermission(groupPermission + "." + group.id())) {
                return group.commands();
            }
        }
        return Collections.emptySet();
    }

    private static List<TabGroup> groups(ConfigurationSection section) {
        List<TabGroup> loaded = new ArrayList<>();
        if (section == null) return loaded;

        for (String id : section.getKeys(false)) {
            Set<String> visible = new HashSet<>();
            collect(section, id, visible, new HashSet<>());
            loaded.add(new TabGroup(id.toLowerCase(Locale.ROOT), section.getInt(id + ".PRIORITY", 0), visible));
        }
        loaded.sort(Comparator.comparingInt(TabGroup::priority).reversed());
        return loaded;
    }

    private static void collect(ConfigurationSection section, String id, Set<String> into, Set<String> seen) {
        String key = key(section, id);
        if (key == null || !seen.add(key)) return;

        into.addAll(labels(section.getStringList(key + ".COMMANDS")));
        List<String> parents = section.isList(key + ".EXTENDS")
            ? section.getStringList(key + ".EXTENDS")
            : List.of(section.getString(key + ".EXTENDS", ""));
        for (String parent : parents) {
            if (!parent.isBlank()) collect(section, parent, into, seen);
        }
    }

    private static String key(ConfigurationSection section, String id) {
        for (String key : section.getKeys(false)) {
            if (key.equalsIgnoreCase(id.trim())) return key;
        }
        return null;
    }

    private static Map<String, List<String>> customActions(ConfigurationSection section) {
        Map<String, List<String>> loaded = new HashMap<>();
        if (section == null) return loaded;

        for (String id : section.getKeys(false)) {
            List<String> actions = section.getStringList(id + ".ACTIONS");
            for (String label : labels(section.getStringList(id + ".COMMANDS"))) loaded.put(label, actions);
        }
        return loaded;
    }

    private static Set<String> labels(List<String> raw) {
        Set<String> labels = new HashSet<>();
        for (String entry : raw) labels.add(root(entry));
        labels.remove("");
        return labels;
    }

    private static String bare(String label) {
        int colon = label.indexOf(':');
        return colon < 0 ? label : label.substring(colon + 1);
    }

    private static String root(String input) {
        String text = input == null ? "" : input.trim();
        if (text.startsWith("/")) text = text.substring(1);
        return text.split(" ", 2)[0].toLowerCase(Locale.ROOT);
    }

    private record TabGroup(String id, int priority, Set<String> commands) {}
}
