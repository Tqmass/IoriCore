package us.iorilabs.bukkit.modules.chatfilter;

import org.bukkit.configuration.ConfigurationSection;

record FilterRule(String id, boolean enabled, FilterAction action, boolean strike) {
    static FilterRule read(ConfigurationSection root, String id, FilterAction fallback) {
        ConfigurationSection section = root == null ? null : root.getConfigurationSection(id);
        if (section == null) return new FilterRule(id, false, fallback, false);
        return new FilterRule(
            id,
            section.getBoolean("ENABLED", true),
            FilterAction.of(section.getString("ACTION"), fallback),
            section.getBoolean("STRIKE", false)
        );
    }
}
