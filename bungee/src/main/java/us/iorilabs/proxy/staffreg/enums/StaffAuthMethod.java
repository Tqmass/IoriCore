package us.iorilabs.proxy.staffreg.enums;

import java.util.Locale;

public enum StaffAuthMethod {
    ANY,
    DISCORD,
    PASSWORD,
    BOTH;

    public static StaffAuthMethod from(String raw) {
        if (raw == null) return ANY;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return ANY;
        }
    }

    public boolean usesDiscord() {
        return this != PASSWORD;
    }

    public boolean acceptsPassword(boolean linked, boolean passwordWhenUnlinked) {
        return this != DISCORD || (!linked && passwordWhenUnlinked);
    }

    public boolean satisfied(boolean linked, boolean password, boolean discord, boolean passwordWhenUnlinked) {
        return switch (this) {
            case ANY -> password || discord;
            case PASSWORD -> password;
            case DISCORD -> linked ? discord : password && passwordWhenUnlinked;
            case BOTH -> password && (discord || !linked);
        };
    }
}
