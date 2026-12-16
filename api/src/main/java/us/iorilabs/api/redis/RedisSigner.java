package us.iorilabs.api.redis;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class RedisSigner {

    public static final String SECRET_ENV = "IORI_REDIS_SECRET";
    public static final long MAX_SKEW_MS = 120_000L;

    private static final String PREFIX = "v1:";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private RedisSigner() {}

    public static String secret(String configured) {
        String env = System.getenv(SECRET_ENV);
        if (env != null && !env.trim().isEmpty()) return env.trim();
        return configured == null ? "" : configured.trim();
    }

    public static boolean enabled(String secret) {
        return secret != null && !secret.isEmpty();
    }

    public static String wrap(String secret, String json) {
        if (!enabled(secret)) return json;

        long now = System.currentTimeMillis();
        return PREFIX + now + ":" + hmac(secret, now + ":" + json) + ":" + json;
    }

    public static String unwrap(String secret, String message) {
        if (message == null) return null;
        if (!message.startsWith(PREFIX)) return enabled(secret) ? null : message;

        int timeEnd = message.indexOf(':', PREFIX.length());
        int signatureEnd = timeEnd < 0 ? -1 : message.indexOf(':', timeEnd + 1);
        if (signatureEnd < 0) return null;

        String json = message.substring(signatureEnd + 1);
        if (!enabled(secret)) return json;

        long sentAt;
        try {
            sentAt = Long.parseLong(message.substring(PREFIX.length(), timeEnd));
        } catch (NumberFormatException ex) {
            return null;
        }
        if (Math.abs(System.currentTimeMillis() - sentAt) > MAX_SKEW_MS) return null;

        byte[] expected = hmac(secret, sentAt + ":" + json).getBytes(StandardCharsets.UTF_8);
        byte[] received = message.substring(timeEnd + 1, signatureEnd).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, received) ? json : null;
    }

    private static String hmac(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                out[i * 2] = HEX[(digest[i] >> 4) & 0x0F];
                out[i * 2 + 1] = HEX[digest[i] & 0x0F];
            }
            return new String(out);
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 unavailable", ex);
        }
    }
}
