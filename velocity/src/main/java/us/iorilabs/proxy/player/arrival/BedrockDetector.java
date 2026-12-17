package us.iorilabs.proxy.player.arrival;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import lombok.experimental.UtilityClass;

@UtilityClass
public class BedrockDetector {

    private static final String UNKNOWN_DEVICE = "Bedrock";

    public static Optional<String> device(UUID uuid) {
        if (uuid == null) return Optional.empty();

        Optional<String> floodgate = floodgate(uuid);
        if (floodgate.isPresent()) return floodgate;

        Optional<String> geyser = geyser(uuid);
        if (geyser.isPresent()) return geyser;

        return uuid.getMostSignificantBits() == 0L ? Optional.of(UNKNOWN_DEVICE) : Optional.empty();
    }

    private static Optional<String> floodgate(UUID uuid) {
        try {
            Class<?> type = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            return describe(type, type.getMethod("getInstance").invoke(null), "getPlayer", "getDeviceOs", uuid);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return Optional.empty();
        }
    }

    private static Optional<String> geyser(UUID uuid) {
        try {
            Class<?> type = Class.forName("org.geysermc.geyser.api.GeyserApi");
            return describe(type, type.getMethod("api").invoke(null), "connectionByUuid", "platform", uuid);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return Optional.empty();
        }
    }

    private static Optional<String> describe(Class<?> type, Object api, String lookup, String device, UUID uuid)
        throws ReflectiveOperationException {
        if (api == null) return Optional.empty();

        Method find = type.getMethod(lookup, UUID.class);
        Object player = find.invoke(api, uuid);
        if (player == null) return Optional.empty();

        Object os = find.getReturnType().getMethod(device).invoke(player);
        return Optional.of(os == null ? UNKNOWN_DEVICE : os.toString());
    }
}
