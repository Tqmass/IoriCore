package us.iorilabs.proxy.staffreg;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import us.iorilabs.staffreg.StaffRegEnums.ChallengeKind;

@Getter
@Setter
@Accessors(fluent = true)
final class StaffLoginSession {

    private final UUID uuid;
    private final String name;
    private final String ipHash;
    private final String maskedIp;
    private final boolean staff;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private volatile boolean loaded;
    private volatile boolean verified;
    private volatile boolean account;
    private volatile boolean linked;
    private volatile boolean passwordOk;
    private volatile boolean mustChange;
    private volatile boolean discordOk;
    private volatile ChallengeKind pending;
    private volatile UUID challengeId;
    private volatile long challengeUntil;
    private volatile long deadline;
    private volatile long nextReminder;
    private volatile long quietUntil;
    private volatile long stepUpUntil;
    private volatile String promptKey;

    StaffLoginSession(UUID uuid, String name, String ipHash, String maskedIp, boolean staff) {
        this.uuid = uuid;
        this.name = name;
        this.ipHash = ipHash;
        this.maskedIp = maskedIp;
        this.staff = staff;
    }

    boolean stepUpFresh() {
        return stepUpUntil > System.currentTimeMillis();
    }

    void resetFactors(ChallengeKind kind) {
        pending = kind;
        passwordOk = false;
        discordOk = false;
        challengeId = null;
        challengeUntil = 0L;
    }
}
