package us.iorilabs.bukkit.modules.chatfilter;

import java.util.Locale;

public enum FilterAction {
    REPLACE,
    CENSOR,
    FIX,
    BLOCK;

    static FilterAction of(String name, FilterAction fallback) {
        try {
            return valueOf(String.valueOf(name).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
