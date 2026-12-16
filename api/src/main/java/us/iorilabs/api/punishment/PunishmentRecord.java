package us.iorilabs.api.punishment;

import java.util.UUID;
import lombok.Builder;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Builder
@Accessors(fluent = true)
public final class PunishmentRecord {

    private final long id;
    private final PunishmentType type;
    private final UUID playerId;
    private final String playerName;
    private final String staffName;
    private final String reason;
    private final long createdAt;
    /** 0 = permanent. */
    private final long expiresAt;
    private final boolean active;
    /** Empty if nobody removed it. */
    private final String revokedBy;
}
