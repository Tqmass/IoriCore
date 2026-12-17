package us.iorilabs.bukkit.modules.chatfilter;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class WordMatcher {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern VOWEL_RUN = Pattern.compile("([aeiou])\\1+");
    private static final Pattern LETTER_RUN = Pattern.compile("(.)\\1{2,}");
    private static final Pattern SEPARATOR = Pattern.compile("[^a-z]+");
    private static final String DISGUISED = "013457@$!|";
    private static final String PLAIN = "oieastasii";

    private final List<String> words = new ArrayList<>();
    private final List<String> roots = new ArrayList<>();

    WordMatcher(List<String> entries) {
        for (String entry : entries) {
            boolean root = entry.startsWith("*");
            String word = normalize(root ? entry.substring(1) : entry);
            if (word.isEmpty()) continue;
            (root ? roots : words).add(word);
        }
    }

    boolean matches(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) return false;
        return contains(normalized) || contains(joinSpelled(normalized));
    }

    String censor(String text) {
        StringBuilder out = new StringBuilder();
        for (String part : text.split("(?<=\\s)|(?=\\s)")) {
            out.append(!part.isBlank() && matches(part) ? "*".repeat(part.length()) : part);
        }
        return out.toString();
    }

    private boolean contains(String normalized) {
        String padded = " " + normalized + " ";
        for (String word : words) if (padded.contains(" " + word + " ")) return true;
        for (String root : roots) if (padded.contains(root)) return true;
        return false;
    }

    // ~ "p u t a" -> "puta"
    private static String joinSpelled(String normalized) {
        StringBuilder out = new StringBuilder();
        boolean previousLetter = false;
        for (String token : normalized.split(" ")) {
            boolean letter = token.length() == 1;
            if (out.length() > 0 && !(letter && previousLetter)) out.append(' ');
            out.append(token);
            previousLetter = letter;
        }
        return out.toString();
    }

    static String normalize(String input) {
        String text = Normalizer.normalize(input.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        text = ACCENTS.matcher(text).replaceAll("");
        StringBuilder plain = new StringBuilder(text.length());
        for (char letter : text.toCharArray()) {
            int index = DISGUISED.indexOf(letter);
            plain.append(index < 0 ? letter : PLAIN.charAt(index));
        }
        text = LETTER_RUN.matcher(plain).replaceAll("$1");
        text = VOWEL_RUN.matcher(text).replaceAll("$1");
        return SEPARATOR.matcher(text).replaceAll(" ").trim();
    }
}
