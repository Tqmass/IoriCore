package us.iorilabs.proxy.discord.enums;

import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum DiscordCommandKey {
    LINK(DiscordAccess.EVERYONE),
    UNLINK(DiscordAccess.EVERYONE),
    PROFILE(DiscordAccess.EVERYONE),
    ONLINE(DiscordAccess.EVERYONE),
    STATUS(DiscordAccess.EVERYONE),
    FIND(DiscordAccess.STAFF),
    HISTORY(DiscordAccess.STAFF),
    BAN(DiscordAccess.STAFF),
    TEMPBAN(DiscordAccess.STAFF),
    UNBAN(DiscordAccess.STAFF),
    MUTE(DiscordAccess.STAFF),
    TEMPMUTE(DiscordAccess.STAFF),
    UNMUTE(DiscordAccess.STAFF),
    WARN(DiscordAccess.STAFF),
    UNWARN(DiscordAccess.STAFF),
    KICK(DiscordAccess.STAFF),
    TICKET(DiscordAccess.EVERYONE),
    TICKET_PANEL(DiscordAccess.ADMIN),
    GIVEAWAY(DiscordAccess.ADMIN),
    ANNOUNCE(DiscordAccess.ADMIN),
    EXECUTE(DiscordAccess.DISABLED);

    private final DiscordAccess defaultAccess;

    public String id() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public boolean punishment() {
        return switch (this) {
            case HISTORY, BAN, TEMPBAN, UNBAN, MUTE, TEMPMUTE, UNMUTE, WARN, UNWARN, KICK -> true;
            default -> false;
        };
    }

    public static DiscordCommandKey fromId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
