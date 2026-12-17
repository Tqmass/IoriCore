package us.iorilabs.proxy.utilities;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextCenter {

    /** Approximate visible width of the server-list MOTD slot. */
    public static final int MOTD_WIDTH = 45;

    // ~ El chat mide 320 píxeles y cada letra tiene su ancho: contando letras, el texto queda torcido.
    private static final int CHAT_PIXELS = 320;
    private static final int SPACE_PIXELS = 4;
    private static final int SYMBOL_PIXELS = 9;
    private static final Pattern BOLD = Pattern.compile("(?i)[&§]l|<bold>|<b>");
    private static final Pattern CENTER = Pattern.compile("(?is)<center>(.*?)</center>");
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern LEGACY = Pattern.compile(
        "(?i)&#[0-9a-f]{6}|§#[0-9a-f]{6}|&#[0-9a-f]{6}|[&§]x([&§][0-9a-f]){6}|[&§][0-9a-fk-or]"
    );

    private TextCenter() {}

    public static String apply(String input) {
        return apply(input, TextCenter::centerChat);
    }

    public static String apply(String input, int width) {
        return apply(input, line -> centerLine(line, width));
    }

    private static String apply(String input, UnaryOperator<String> center) {
        if (input == null || input.isEmpty()) return "";
        if (!input.toLowerCase().contains("<center>")) return input;

        Matcher matcher = CENTER.matcher(input);
        StringBuffer out = new StringBuffer();

        while (matcher.find()) {
            String inner = matcher.group(1).strip();
            matcher.appendReplacement(out, Matcher.quoteReplacement(center.apply(inner)));
        }

        matcher.appendTail(out);
        return out.toString();
    }

    private static String centerChat(String input) {
        if (input.isBlank()) return input;
        String plain = stripFormatting(input);
        boolean bold = BOLD.matcher(input).find();
        int pixels = plain
            .chars()
            .map(letter -> pixels(letter) + (bold && letter != ' ' ? 1 : 0))
            .sum();
        return " ".repeat(Math.max(0, (CHAT_PIXELS - pixels) / 2 / SPACE_PIXELS)) + input;
    }

    private static int pixels(int letter) {
        if (letter > 0xFF) return SYMBOL_PIXELS;
        if ("i!.,:;|¡".indexOf(letter) >= 0) return 2;
        if ("l'`".indexOf(letter) >= 0) return 3;
        if (" It[]í".indexOf(letter) >= 0) return SPACE_PIXELS;
        if ("fk(){}<>\"*".indexOf(letter) >= 0) return 5;
        if ("@~".indexOf(letter) >= 0) return 7;
        return 6;
    }

    /** Centers every line of a multi-line MOTD (server list). */
    public static String centerMotd(String block) {
        return centerMotd(block, MOTD_WIDTH);
    }

    public static String centerMotd(String block, int width) {
        if (block == null || block.isEmpty()) return "";

        String[] lines = block.split("\\R", -1);
        List<String> out = new ArrayList<>(lines.length);

        for (String line : lines) {
            out.add(centerLine(line.stripLeading(), width));
        }

        return String.join("\n", out);
    }

    public static String centerLine(String input, int width) {
        if (input == null) return "";
        if (input.isBlank()) return input;

        String plain = stripFormatting(input);
        int pad = Math.max(0, (width - plain.length()) / 2);
        if (pad == 0) return input;

        return " ".repeat(pad) + input;
    }

    public static String stripFormatting(String input) {
        if (input == null || input.isEmpty()) return "";

        String value = TAG.matcher(input).replaceAll("");
        return LEGACY.matcher(value).replaceAll("");
    }
}
