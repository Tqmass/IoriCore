package us.iorilabs.proxy.discord.enums;

import java.util.Locale;

public enum DiscordAccess {
    EVERYONE,
    STAFF,
    ADMIN,
    DISABLED;

    public static DiscordAccess fromName(String raw, DiscordAccess fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return DISABLED;
        }
    }
}
