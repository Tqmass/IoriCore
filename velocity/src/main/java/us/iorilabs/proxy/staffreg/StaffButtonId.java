package us.iorilabs.proxy.staffreg;

import java.util.Optional;
import java.util.UUID;
import us.iorilabs.staffreg.StaffRegEnums.ButtonAction;

public record StaffButtonId(ButtonAction action, UUID challengeId, String token) {
    private static final String PREFIX = "staffauth";

    public String encode() {
        return String.join(":", PREFIX, action.name(), challengeId.toString(), token);
    }

    public static Optional<StaffButtonId> parse(String raw) {
        if (raw == null || !raw.startsWith(PREFIX + ":")) return Optional.empty();

        String[] parts = raw.split(":");
        if (parts.length != 4 || parts[3].isBlank()) return Optional.empty();
        try {
            return Optional.of(new StaffButtonId(ButtonAction.valueOf(parts[1]), UUID.fromString(parts[2]), parts[3]));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
