package us.iorilabs.bukkit.modules.joineffects;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.util.ItemToken;

public record JoinCosmetic(
    String id,
    String display,
    List<String> description,
    ItemToken icon,
    String permission,
    List<JoinStep> steps
) {
    public static final String ALL_PERMISSION = "ioricore.joineffect.*";

    public static JoinCosmetic read(ConfigurationSection section, Logger logger) {
        List<JoinStep> steps = new ArrayList<>();
        for (String line : section.getStringList("STEPS")) {
            JoinStep step = JoinStep.parse(line);
            if (step == null) logger.warning(
                "join-effects.yml · " + section.getName() + ": invalid step '" + line + "'"
            );
            else steps.add(step);
        }
        String id = section.getName().toLowerCase(Locale.ROOT);
        return new JoinCosmetic(
            id,
            section.getString("NAME", id),
            section.getStringList("DESCRIPTION"),
            ItemToken.parse(section.getString("ICON", "NETHER_STAR")),
            section.getString("PERMISSION", "").trim(),
            List.copyOf(steps)
        );
    }

    public boolean usableBy(Player player) {
        return permission.isEmpty() || player.hasPermission(permission) || player.hasPermission(ALL_PERMISSION);
    }
}
