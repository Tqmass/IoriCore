package us.iorilabs.proxy.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public final class DiscordCommunityConfig {

    private static final int MAX_CATEGORIES = 25;

    private final Tickets tickets;
    private final Giveaways giveaways;
    private final Map<String, String> messages = new LinkedHashMap<>();

    public DiscordCommunityConfig(YamlConfig yaml) {
        this.tickets = new Tickets(yaml.section("TICKETS"));
        this.giveaways = new Giveaways(yaml.section("GIVEAWAYS"));
        yaml.getSection("MESSAGES").forEach((name, value) -> messages.put(key(name), String.valueOf(value)));
    }

    public String message(String name, Map<String, String> placeholders) {
        String text = messages.getOrDefault(key(name), name);
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            text = text.replace("%" + entry.getKey() + "%", entry.getValue() == null ? "" : entry.getValue());
        }
        return text;
    }

    private static String key(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT).replace('_', '-');
    }

    private static List<String> ids(YamlConfig section, String key) {
        return section
            .getStringList(key)
            .stream()
            .map(String::trim)
            .filter(id -> !id.isEmpty())
            .toList();
    }

    private static DiscordConfig.EmbedTemplate embed(YamlConfig section, String key) {
        return new DiscordConfig.EmbedTemplate(section.section("EMBEDS").section(key));
    }

    @Getter
    @Accessors(fluent = true)
    public static final class Tickets {

        private final boolean enabled;
        private final int maxOpen;
        private final int cooldownSeconds;
        private final boolean requireLinked;
        private final String logChannelId;
        private final boolean transcriptToUser;
        private final int deleteAfterSeconds;
        private final boolean rating;
        private final String openMessage;
        private final DiscordConfig.EmbedTemplate panel;
        private final DiscordConfig.EmbedTemplate opened;
        private final DiscordConfig.EmbedTemplate closed;
        private final Map<String, Category> categories = new LinkedHashMap<>();

        Tickets(YamlConfig section) {
            this.enabled = section.getBoolean("ENABLED", true);
            this.maxOpen = Math.max(1, section.getInt("MAX-OPEN-PER-USER", 1));
            this.cooldownSeconds = Math.max(0, section.getInt("COOLDOWN-SECONDS", 120));
            this.requireLinked = section.getBoolean("REQUIRE-LINKED", false);
            this.logChannelId = section.getString("LOG-CHANNEL-ID", "").trim();
            this.transcriptToUser = section.getBoolean("TRANSCRIPT-TO-USER", true);
            this.deleteAfterSeconds = Math.max(3, section.getInt("DELETE-AFTER-SECONDS", 10));
            this.rating = section.getBoolean("RATING", true);
            this.openMessage = section.getString("OPEN-MESSAGE", "%mention% %staff%").trim();
            this.panel = embed(section, "PANEL");
            this.opened = embed(section, "OPENED");
            this.closed = embed(section, "CLOSED");
            for (String name : section.getSection("CATEGORIES").keySet()) {
                if (categories.size() >= MAX_CATEGORIES) break;
                String id = key(name);
                categories.put(id, new Category(section.section("CATEGORIES").section(name), id, openMessage, opened));
            }
        }
    }

    @Getter
    @Accessors(fluent = true)
    public static final class Category {

        private final String id;
        private final String name;
        private final String emoji;
        private final String description;
        private final String discordCategoryId;
        private final List<String> staffRoleIds;
        private final String channelName;
        private final String question;
        private final String openMessage;
        private final DiscordConfig.EmbedTemplate opened;

        Category(YamlConfig section, String id, String openMessage, DiscordConfig.EmbedTemplate opened) {
            this.id = id;
            this.name = section.getString("NAME", id).trim();
            this.emoji = section.getString("EMOJI", "").trim();
            this.description = section.getString("DESCRIPTION", "").trim();
            this.discordCategoryId = section.getString("DISCORD-CATEGORY-ID", "").trim();
            this.staffRoleIds = ids(section, "STAFF-ROLE-IDS");
            this.channelName = section.getString("CHANNEL-NAME", "ticket-%number%").trim();
            this.question = section.getString("QUESTION", "").trim();
            this.openMessage = section.getString("OPEN-MESSAGE", openMessage).trim();
            this.opened = section.getSection("OPENED").isEmpty()
                ? opened
                : new DiscordConfig.EmbedTemplate(section.section("OPENED"));
        }
    }

    @Getter
    @Accessors(fluent = true)
    public static final class Giveaways {

        private final boolean enabled;
        private final boolean requireLinked;
        private final List<String> requiredRoleIds;
        private final DiscordConfig.EmbedTemplate active;
        private final DiscordConfig.EmbedTemplate ended;

        Giveaways(YamlConfig section) {
            this.enabled = section.getBoolean("ENABLED", true);
            this.requireLinked = section.getBoolean("REQUIRE-LINKED", true);
            this.requiredRoleIds = ids(section, "REQUIRED-ROLE-IDS");
            this.active = embed(section, "ACTIVE");
            this.ended = embed(section, "ENDED");
        }
    }
}
