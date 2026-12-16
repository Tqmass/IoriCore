package us.iorilabs.proxy.utilities;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.function.Predicate;
import lombok.experimental.UtilityClass;

@UtilityClass
public class ShortId {

    private static final char[] ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    public String next(int length, Predicate<String> taken) {
        while (true) {
            char[] out = new char[length];
            for (int i = 0; i < length; i++) out[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
            String id = new String(out);
            if (taken == null || !taken.test(id)) return id;
        }
    }

    public String normalize(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }
}
