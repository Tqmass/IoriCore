package us.iorilabs.bukkit.modules.accountbrand.enums;

import us.iorilabs.api.messaging.PlayerProfilePayload;

public enum AccountKind {
    BEDROCK("ACCOUNT-BRAND.ACCOUNT-BEDROCK"),
    PREMIUM("ACCOUNT-BRAND.ACCOUNT-PREMIUM"),
    CRACKED("ACCOUNT-BRAND.ACCOUNT-CRACKED"),
    UNKNOWN("ACCOUNT-BRAND.ACCOUNT-UNKNOWN");

    private final String messageKey;

    AccountKind(String messageKey) {
        this.messageKey = messageKey;
    }

    public static AccountKind of(PlayerProfilePayload profile) {
        if (profile == null) return UNKNOWN;
        for (AccountKind kind : values()) {
            if (kind.name().equals(profile.account())) return kind;
        }
        return UNKNOWN;
    }

    public String messageKey() {
        return messageKey;
    }
}
