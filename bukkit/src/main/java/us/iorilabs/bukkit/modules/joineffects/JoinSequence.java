package us.iorilabs.bukkit.modules.joineffects;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

public record JoinSequence(
    String id,
    int priority,
    boolean firstJoin,
    String permission,
    List<String> worlds,
    int delay,
    int cooldownSeconds,
    List<JoinStep> steps
) {
    public static JoinSequence read(ConfigurationSection section, Logger logger) {
        List<JoinStep> steps = new ArrayList<>();
        for (String line : section.getStringList("STEPS")) {
            JoinStep step = JoinStep.parse(line);
            if (step == null) logger.warning(
                "join-effects.yml · " + section.getName() + ": invalid step '" + line + "'"
            );
            else steps.add(step);
        }
        return new JoinSequence(
            section.getName(),
            section.getInt("PRIORITY", 0),
            section.getBoolean("FIRST-JOIN", false),
            section.getString("PERMISSION", "").trim(),
            section.getStringList("WORLDS"),
            Math.max(0, section.getInt("DELAY", 10)),
            Math.max(0, section.getInt("COOLDOWN", 0)),
            List.copyOf(steps)
        );
    }

    public boolean matches(Player player, boolean first) {
        if (firstJoin && !first) return false;
        if (!worlds.isEmpty() && worlds.stream().noneMatch(player.getWorld().getName()::equalsIgnoreCase)) return false;
        return permission.isEmpty() || player.hasPermission(permission);
    }
}
