package us.iorilabs.proxy.utilities;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextNames {

    private static final Pattern WORD = Pattern.compile("[^-_ ]+");
    private static final int ACRONYM_LENGTH = 3;

    private TextNames() {}

    public static String displayServer(String raw) {
        if (raw == null || raw.isBlank()) return "?";

        return WORD.matcher(raw.trim()).replaceAll(match -> Matcher.quoteReplacement(word(match.group())));
    }

    private static String word(String raw) {
        if (raw.length() <= ACRONYM_LENGTH) return raw.toUpperCase(Locale.ROOT);
        return raw.substring(0, 1).toUpperCase(Locale.ROOT) + raw.substring(1).toLowerCase(Locale.ROOT);
    }
}
