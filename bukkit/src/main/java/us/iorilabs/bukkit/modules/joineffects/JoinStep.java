package us.iorilabs.bukkit.modules.joineffects;

import java.util.Locale;

public record JoinStep(int tick, String action, String argument) {
    public static JoinStep parse(String line) {
        String[] parts = line == null ? new String[0] : line.trim().split("\\s+", 3);
        if (parts.length < 2) return null;
        try {
            int tick = Math.max(0, Integer.parseInt(parts[0]));
            return new JoinStep(tick, parts[1].toLowerCase(Locale.ROOT), parts.length == 3 ? parts[2] : "");
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
