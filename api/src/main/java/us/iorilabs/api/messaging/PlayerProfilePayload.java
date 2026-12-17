package us.iorilabs.api.messaging;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public final class PlayerProfilePayload {

    public static final int MAX_LENGTH = 128;

    private static final String SEPARATOR = "|";

    private final boolean networkJoin;
    private final String account;
    private final String device;
    private final String country;
    private final int joins;
    private final int joinNumber;

    public byte[] encode() {
        String text = String.join(
            SEPARATOR,
            networkJoin ? "1" : "0",
            clean(account),
            clean(device),
            clean(country),
            String.valueOf(joins),
            String.valueOf(joinNumber)
        );
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(body.length + 1)
            .put(PluginMessageType.PLAYER_PROFILE.id())
            .put(body)
            .array();
    }

    public static PlayerProfilePayload decode(byte[] message) {
        if (message == null || message.length < 2 || message.length > MAX_LENGTH) return null;
        if (message[0] != PluginMessageType.PLAYER_PROFILE.id()) return null;

        String[] parts = new String(message, 1, message.length - 1, StandardCharsets.UTF_8).split("\\|", -1);
        if (parts.length != 6) return null;
        try {
            return new PlayerProfilePayload(
                "1".equals(parts[0]),
                parts[1],
                parts[2],
                parts[3],
                Integer.parseInt(parts[4]),
                Integer.parseInt(parts[5])
            );
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String clean(String value) {
        if (value == null) return "";
        String text = value.replace(SEPARATOR, "").trim();
        return text.length() > 20 ? text.substring(0, 20) : text;
    }
}
