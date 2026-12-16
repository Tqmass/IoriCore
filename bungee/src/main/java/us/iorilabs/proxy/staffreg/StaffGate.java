package us.iorilabs.proxy.staffreg;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StaffGate {

    private static final Set<UUID> HELD = ConcurrentHashMap.newKeySet();

    private StaffGate() {}

    public static boolean held(UUID uuid) {
        return uuid != null && HELD.contains(uuid);
    }

    static void hold(UUID uuid) {
        if (uuid != null) HELD.add(uuid);
    }

    static void release(UUID uuid) {
        if (uuid != null) HELD.remove(uuid);
    }
}
