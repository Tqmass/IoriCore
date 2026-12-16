package us.iorilabs.api.player;

import lombok.Builder;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Builder(toBuilder = true)
@Accessors(fluent = true)
public final class PlayerStats {

    public static final PlayerStats EMPTY = PlayerStats.builder().build();

    private final int kills;
    private final int deaths;
    private final int friends;
    private final long playtimeMillis;
    private final long firstJoin;
    private final long lastJoin;
}
