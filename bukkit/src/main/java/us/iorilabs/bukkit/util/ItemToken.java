package us.iorilabs.bukkit.util;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public record ItemToken(Material material, short data) {
    // ~ "RED_WOOL/WOOL:14": the first name this server version knows wins, so one line serves 1.8 and 1.13+
    public static ItemToken parse(String token) {
        if (token == null) return null;
        for (String option : token.trim().split("/")) {
            String[] parts = option.trim().split(":", 2);
            Material material = Material.matchMaterial(parts[0].trim());
            if (material == null) continue;
            short data = 0;
            if (parts.length == 2) {
                try {
                    data = Short.parseShort(parts[1].trim());
                } catch (NumberFormatException ignored) {}
            }
            return new ItemToken(material, data);
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    public ItemStack stack() {
        return new ItemStack(material, 1, data);
    }
}
