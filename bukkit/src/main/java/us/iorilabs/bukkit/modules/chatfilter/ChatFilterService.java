package us.iorilabs.bukkit.modules.chatfilter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.util.DisplayYaml;

public final class ChatFilterService {

    private static final String FILE = "chat-filter.yml";
    private static final String BYPASS = "ioricore.chatfilter.bypass";
    private static final String ALERTS = "ioricore.chatfilter.alerts";
    private static final Pattern LINK = Pattern.compile(
        "(?i)(?:https?://|www\\.)\\S+" +
            "|\\b(?:[a-z0-9-]+\\.)+(?:com|net|org|gg|es|io|me|xyz|club|fun|pro|online|store|shop|tk|ml|lat|mx|ar|cl|co|pe)\\b\\S*" +
            "|\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d{2,5})?\\b"
    );

    private final IoriCorePlugin plugin;
    private final WordMatcher words;
    private final List<Pattern> patterns = new ArrayList<>();
    private final List<String> replacements;
    private final List<String> allowedLinks;
    private final Map<Integer, List<String>> punishments = new ConcurrentHashMap<>();
    private final Map<UUID, Activity> activity = new ConcurrentHashMap<>();
    private final FilterRule wordRule;
    private final FilterRule linkRule;
    private final FilterRule capsRule;
    private final FilterRule floodRule;
    private final FilterRule repeatRule;
    private final FilterRule speedRule;
    private final boolean privateMessages;
    private final boolean warn;
    private final boolean alertStaff;
    private final int capsLetters;
    private final int capsPercent;
    private final int floodRepeats;
    private final long repeatMillis;
    private final int repeatTimes;
    private final long speedMillis;
    private final long strikeMillis;

    ChatFilterService(IoriCorePlugin plugin) {
        this.plugin = plugin;
        FileConfiguration yaml = DisplayYaml.load(plugin, FILE);
        ConfigurationSection rules = yaml.getConfigurationSection("RULES");
        wordRule = FilterRule.read(rules, "WORDS", FilterAction.REPLACE);
        linkRule = FilterRule.read(rules, "LINKS", FilterAction.BLOCK);
        capsRule = FilterRule.read(rules, "CAPS", FilterAction.FIX);
        floodRule = FilterRule.read(rules, "FLOOD", FilterAction.FIX);
        repeatRule = FilterRule.read(rules, "REPEAT", FilterAction.BLOCK);
        speedRule = FilterRule.read(rules, "SPEED", FilterAction.BLOCK);
        words = new WordMatcher(yaml.getStringList("WORDS"));
        replacements = yaml.getStringList("REPLACEMENTS");
        allowedLinks = yaml.getStringList("RULES.LINKS.ALLOWED");
        privateMessages = yaml.getBoolean("PRIVATE-MESSAGES", true);
        warn = yaml.getBoolean("WARN-PLAYER", true);
        alertStaff = yaml.getBoolean("ALERT-STAFF", true);
        capsLetters = yaml.getInt("RULES.CAPS.MIN-LETTERS", 20);
        capsPercent = yaml.getInt("RULES.CAPS.PERCENT", 80);
        floodRepeats = Math.max(2, yaml.getInt("RULES.FLOOD.MAX-REPEATED", 15));
        repeatMillis = yaml.getLong("RULES.REPEAT.SECONDS", 15) * 1000L;
        repeatTimes = Math.max(2, yaml.getInt("RULES.REPEAT.TIMES", 3));
        speedMillis = (long) (yaml.getDouble("RULES.SPEED.SECONDS", 1) * 1000D);
        strikeMillis = yaml.getLong("STRIKES.RESET-MINUTES", 30) * 60_000L;
        loadPatterns(yaml.getStringList("PATTERNS"));
        loadPunishments(yaml.getConfigurationSection("STRIKES.COMMANDS"));
    }

    private void loadPatterns(List<String> lines) {
        for (String line : lines) {
            try {
                patterns.add(Pattern.compile(line, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException ex) {
                plugin.getLogger().warning(FILE + " · invalid pattern '" + line + "'");
            }
        }
    }

    private void loadPunishments(ConfigurationSection section) {
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                punishments.put(Integer.parseInt(key), section.getStringList(key));
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning(FILE + " · STRIKES.COMMANDS." + key + " is not a number");
            }
        }
    }

    public String filterPrivate(Player player, String message) {
        return privateMessages ? filter(player, message) : message;
    }

    public String filter(Player player, String message) {
        if (player.hasPermission(BYPASS)) return message;

        Activity state = activity.computeIfAbsent(player.getUniqueId(), id -> new Activity());
        long now = System.currentTimeMillis();
        String normalized = message.trim().toLowerCase(Locale.ROOT);
        if (speedRule.enabled() && now - state.lastAt < speedMillis) return punish(player, message, message, speedRule);
        boolean again = normalized.equals(state.lastText) && now - state.lastAt < repeatMillis;
        state.sameCount = again ? state.sameCount + 1 : 1;
        state.lastAt = now;
        state.lastText = normalized;
        if (repeatRule.enabled() && state.sameCount >= repeatTimes) return punish(player, message, message, repeatRule);

        if (wordRule.enabled() && forbidden(message)) {
            return punish(player, message, words.censor(message), wordRule);
        }
        if (linkRule.enabled() && unknownLink(message)) {
            return punish(player, message, LINK.matcher(message).replaceAll("***"), linkRule);
        }

        String text = message;
        if (floodRule.enabled()) {
            String fixed = text.replaceAll("(.)\\1{" + floodRepeats + ",}", "$1$1");
            if (!fixed.equals(text)) text = punish(player, text, fixed, floodRule);
        }
        if (text != null && capsRule.enabled() && shouting(text)) {
            text = punish(player, text, text.toLowerCase(Locale.ROOT), capsRule);
        }
        return text;
    }

    void forget(UUID playerId) {
        Activity state = activity.get(playerId);
        if (state != null && System.currentTimeMillis() - state.strikeAt > strikeMillis) activity.remove(playerId);
    }

    private boolean forbidden(String message) {
        if (words.matches(message)) return true;
        return patterns.stream().anyMatch(pattern -> pattern.matcher(message).find());
    }

    private boolean unknownLink(String message) {
        Matcher matcher = LINK.matcher(message);
        while (matcher.find()) {
            String link = matcher
                .group()
                .toLowerCase(Locale.ROOT)
                .replaceFirst("^https?://", "")
                .replaceFirst("^www\\.", "");
            if (
                allowedLinks.stream().noneMatch(allowed -> permits(allowed.toLowerCase(Locale.ROOT), link))
            ) return true;
        }
        return false;
    }

    private static boolean permits(String allowed, String link) {
        if (allowed.indexOf('/') >= 0) return link.equals(allowed) || link.startsWith(allowed + "/");
        String host = link.replaceFirst("[/:?#].*$", "");
        return host.equals(allowed) || host.endsWith("." + allowed);
    }

    private boolean shouting(String text) {
        long letters = text.chars().filter(Character::isLetter).count();
        long upper = text.chars().filter(Character::isUpperCase).count();
        return letters >= capsLetters && upper * 100 >= letters * capsPercent;
    }

    private String punish(Player player, String original, String cleaned, FilterRule rule) {
        if (warn && rule.warn()) {
            player.sendMessage(plugin.language().raw(player, "CHAT-FILTER.WARN-" + rule.id()));
        }
        if (rule.strike()) {
            alert(player, original, rule);
            strike(player);
        }
        return switch (rule.action()) {
            case BLOCK -> null;
            case REPLACE -> replacements.isEmpty()
                ? null
                : replacements.get(ThreadLocalRandom.current().nextInt(replacements.size()));
            case CENSOR, FIX -> cleaned.equals(original) ? null : cleaned;
        };
    }

    private void alert(Player player, String original, FilterRule rule) {
        plugin.getLogger().info("[ChatFilter] " + player.getName() + " (" + rule.id() + "): " + original);
        if (!alertStaff) return;
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.equals(player) || !staff.hasPermission(ALERTS)) continue;
            String line = plugin.language().raw(staff, "CHAT-FILTER.STAFF-ALERT", "player", player.getName());
            staff.sendMessage(line.replace("<message>", original));
        }
    }

    private void strike(Player player) {
        int strikes = activity.computeIfAbsent(player.getUniqueId(), id -> new Activity()).strike(strikeMillis);
        List<String> commands = punishments.get(strikes);
        if (commands == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (String command : commands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("{player}", player.getName()));
            }
        });
    }

    private static final class Activity {

        private volatile long lastAt;
        private volatile String lastText = "";
        private volatile int sameCount;
        private volatile long strikeAt;
        private int strikes;

        private synchronized int strike(long resetMillis) {
            long now = System.currentTimeMillis();
            strikes = now - strikeAt > resetMillis ? 1 : strikes + 1;
            strikeAt = now;
            return strikes;
        }
    }
}
