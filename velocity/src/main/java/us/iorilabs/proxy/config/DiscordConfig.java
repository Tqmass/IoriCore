package us.iorilabs.proxy.config;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.experimental.Accessors;
import us.iorilabs.proxy.discord.enums.DiscordAccess;
import us.iorilabs.proxy.discord.enums.DiscordCommandKey;
import us.iorilabs.proxy.discord.enums.DiscordPunishmentType;

@Getter
@Accessors(fluent = true)
public final class DiscordConfig {

    private static final List<String> CHANNEL_KEYS = List.of(
        "staff-chat",
        "punishments",
        "staff-auth",
        "security",
        "command-log",
        "welcome",
        "goodbye",
        "boost",
        "store",
        "status"
    );

    private final boolean enabled;
    private final String token;
    private final String guildId;
    private final boolean slashCommands;
    private final boolean prefixCommands;
    private final String prefix;
    private final List<String> staffChannels;
    private final List<String> punishmentCommandChannels;
    private final List<String> staffRoleIds;
    private final List<String> adminRoleIds;
    private final List<String> executeAllowed;
    private final boolean sendWebhookEvents;
    private final Map<DiscordCommandKey, CommandRule> commands;
    private final Map<String, String> channels;
    private final Map<String, String> punishmentChannels;
    private final Map<String, String> replies;
    private final Map<String, EmbedTemplate> embeds;
    private final StaffChatBlock staffChat;
    private final LinkBlock link;
    private final BridgeConfig bridge;
    private final Toggle welcome;
    private final Toggle goodbye;
    private final Toggle boost;
    private final Toggle status;
    private final Toggle punishments;
    private final StoreBlock store;

    public DiscordConfig(YamlConfig yaml, boolean donationsModule, boolean punishmentsModule) {
        this.enabled = botEnabled(yaml);
        this.token = credential(yaml, "TOKEN");
        this.guildId = credential(yaml, "GUILD-ID");

        YamlConfig commandsYaml = yaml.section("COMMANDS");
        this.slashCommands = commandsYaml.getBoolean("SLASH", true);
        this.prefixCommands = commandsYaml.getBoolean("PREFIX-ENABLED", false);
        this.prefix = commandsYaml.getString("PREFIX", "!").trim();
        this.staffChannels = ids(commandsYaml.section("CHANNELS").getStringList("STAFF"));
        this.punishmentCommandChannels = ids(commandsYaml.section("CHANNELS").getStringList("PUNISHMENTS"));
        this.staffRoleIds = ids(yaml.section("ROLES").getStringList("STAFF"));
        this.adminRoleIds = ids(yaml.section("ROLES").getStringList("ADMIN"));
        this.executeAllowed = commandsYaml
            .section("LIST")
            .section("EXECUTE")
            .getStringList("ALLOWED")
            .stream()
            .map(value -> value.trim().toLowerCase(Locale.ROOT))
            .filter(value -> !value.isEmpty())
            .toList();
        this.commands = readCommands(commandsYaml.section("LIST"));

        this.channels = readStrings(yaml.section("CHANNELS"), CHANNEL_KEYS);
        this.punishmentChannels = readStrings(
            yaml.section("PUNISHMENT-CHANNELS"),
            java.util.Arrays.stream(DiscordPunishmentType.values())
                .map(type -> key(type.name()))
                .toList()
        );
        this.replies = readReplies(yaml.getSection("REPLIES"));
        this.embeds = readEmbeds(yaml);

        YamlConfig events = yaml.section("EVENTS");
        this.welcome = new Toggle(events.getBoolean("WELCOME", true));
        this.goodbye = new Toggle(events.getBoolean("GOODBYE", true));
        this.boost = new Toggle(events.getBoolean("BOOST", true));
        this.status = new Toggle(command(DiscordCommandKey.STATUS).access() != DiscordAccess.DISABLED);
        this.punishments = new Toggle(punishmentsModule && events.getBoolean("PUNISHMENTS", true));
        this.store = new StoreBlock(events.getBoolean("STORE", true), donationsModule);
        this.sendWebhookEvents = events.getBoolean("NETWORK-ALERTS", true);

        this.staffChat = new StaffChatBlock(yaml.section("STAFF-CHAT"));
        this.link = new LinkBlock(yaml.section("LINK"));
        this.bridge = new BridgeConfig(yaml.section("BRIDGE"));
    }

    public static boolean botEnabled(YamlConfig yaml) {
        return (
            yaml.getBoolean("ENABLED", false) ||
            yaml.getBoolean("BOT.ENABLED", false) ||
            yaml.getBoolean("BOTS.PRIMARY.ENABLED", false)
        );
    }

    public static String credential(YamlConfig yaml, String key) {
        for (String path : List.of(key, "BOTS.PRIMARY." + key, "BOT." + key)) {
            String value = yaml.getString(path, "").trim();
            if (!value.isBlank()) return value;
        }
        return "";
    }

    public boolean hasToken() {
        return !token.isBlank();
    }

    public String channel(String name) {
        return name == null ? "" : channels.getOrDefault(key(name), "");
    }

    public List<String> allowedChannels(DiscordCommandKey name) {
        return name.punishment() && !punishmentCommandChannels.isEmpty() ? punishmentCommandChannels : staffChannels;
    }

    public CommandRule command(DiscordCommandKey name) {
        return commands.getOrDefault(name, CommandRule.DISABLED);
    }

    public boolean commandEnabled(String name) {
        DiscordCommandKey found = DiscordCommandKey.fromId(name);
        return found != null && command(found).access() != DiscordAccess.DISABLED;
    }

    public String reply(String name, Map<String, String> placeholders) {
        String text = replies.getOrDefault(key(name), name);
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            text = text.replace("%" + entry.getKey() + "%", entry.getValue() == null ? "" : entry.getValue());
        }
        return text;
    }

    public EmbedTemplate embed(String name) {
        return name == null ? EmbedTemplate.EMPTY : embeds.getOrDefault(key(name), EmbedTemplate.EMPTY);
    }

    public String punishmentChannelId(DiscordPunishmentType type) {
        String specific = type == null ? "" : punishmentChannels.getOrDefault(key(type.name()), "");
        return specific.isBlank() ? channel("punishments") : specific;
    }

    private static Map<DiscordCommandKey, CommandRule> readCommands(YamlConfig list) {
        Map<DiscordCommandKey, CommandRule> out = new EnumMap<>(DiscordCommandKey.class);
        for (DiscordCommandKey command : DiscordCommandKey.values()) {
            YamlConfig section = list.section(command.name());
            String description = section.getString("DESCRIPTION", "").trim();
            if (description.isEmpty()) description = command.id();
            if (description.length() > 100) description = description.substring(0, 100);
            out.put(
                command,
                new CommandRule(
                    DiscordAccess.fromName(section.getString("ACCESS", ""), command.defaultAccess()),
                    description
                )
            );
        }
        return out;
    }

    private static Map<String, String> readStrings(YamlConfig section, List<String> keys) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String name : keys) {
            out.put(name, section.getString(name, "").trim());
        }
        return Map.copyOf(out);
    }

    private static Map<String, String> readReplies(Map<String, Object> section) {
        Map<String, String> out = new LinkedHashMap<>();
        section.forEach((name, value) -> {
            if (value != null) out.put(key(name), String.valueOf(value));
        });
        return Map.copyOf(out);
    }

    private static Map<String, EmbedTemplate> readEmbeds(YamlConfig yaml) {
        Map<String, EmbedTemplate> out = new LinkedHashMap<>();
        for (String name : yaml.getSection("EMBEDS").keySet()) {
            out.put(key(name), new EmbedTemplate(yaml.section("EMBEDS").section(name)));
        }
        return Map.copyOf(out);
    }

    private static List<String> ids(List<String> raw) {
        return raw
            .stream()
            .map(value -> String.valueOf(value).trim())
            .filter(value -> !value.isEmpty())
            .toList();
    }

    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public record CommandRule(DiscordAccess access, String description) {
        static final CommandRule DISABLED = new CommandRule(DiscordAccess.DISABLED, "");
    }

    public record Toggle(boolean enabled) {}

    public record StoreBlock(boolean enabled, boolean donationsModule) {}

    @Getter
    @Accessors(fluent = true)
    public static final class StaffChatBlock {

        private final boolean enabled;
        private final String webhookUrl;
        private final String username;
        private final String avatarUrl;
        private final String format;

        StaffChatBlock(YamlConfig section) {
            this.enabled = section.getBoolean("ENABLED", true);
            this.webhookUrl = section.getString("WEBHOOK-URL", "").trim();
            this.username = section.getString("USERNAME", "%player%").trim();
            this.avatarUrl = section.getString("AVATAR-URL", "").trim();
            this.format = section.getString("FORMAT", "**[%server%]** %message%").trim();
        }
    }

    @Getter
    @Accessors(fluent = true)
    public static final class LinkBlock {

        private final int codeTtlSeconds;
        private final int cooldownSeconds;
        private final int redeemCooldownSeconds;
        private final String linkedRoleId;
        private final boolean syncNickname;
        private final String nicknameFormat;
        private final Map<String, String> rankRoles;

        LinkBlock(YamlConfig section) {
            this.codeTtlSeconds = Math.max(60, section.getInt("CODE-TTL-SECONDS", 300));
            this.cooldownSeconds = Math.max(0, section.getInt("COOLDOWN-SECONDS", 30));
            this.redeemCooldownSeconds = Math.max(1, section.getInt("REDEEM-COOLDOWN-SECONDS", 5));
            this.linkedRoleId = section.getString("LINKED-ROLE-ID", "").trim();
            this.syncNickname = section.getBoolean("SYNC-NICKNAME", false);
            this.nicknameFormat = section.getString("NICKNAME-FORMAT", "%player%").trim();

            Map<String, String> roles = new LinkedHashMap<>();
            section.getSection("RANK-ROLES").forEach((group, role) -> {
                String id = role == null ? "" : String.valueOf(role).trim();
                if (!id.isEmpty()) roles.put(key(group), id);
            });
            this.rankRoles = Map.copyOf(roles);
        }

        public String rankRole(String group) {
            return group == null || group.isBlank() ? "" : rankRoles.getOrDefault(key(group), "");
        }
    }

    @Getter
    @Accessors(fluent = true)
    public static final class BridgeConfig {

        private final boolean enabled;
        private final String channelIn;
        private final boolean signEvents;
        private final String secretEnv;

        BridgeConfig(YamlConfig section) {
            this.enabled = section.getBoolean("ENABLED", true);
            this.channelIn = section.getString("CHANNEL-IN", "royalctw:discord:in").trim();
            this.signEvents = section.getBoolean("SIGN-EVENTS", true);
            this.secretEnv = section.getString("SECRET-ENV", "ROYALCTW_BRIDGE_SECRET").trim();
        }
    }

    @Getter
    @Accessors(fluent = true)
    public static final class EmbedTemplate {

        public static final EmbedTemplate EMPTY = new EmbedTemplate("#5865F2", "", "", "", "", "", "", true);

        private final String color;
        private final String authorName;
        private final String authorIconUrl;
        private final String title;
        private final String description;
        private final String footer;
        private final String thumbnailUrl;
        private final boolean timestamp;

        EmbedTemplate(YamlConfig section) {
            this(
                section.getString("COLOR", "#5865F2"),
                section.getString("AUTHOR-NAME", ""),
                section.getString("AUTHOR-ICON-URL", ""),
                section.getString("TITLE", ""),
                section.getString("DESCRIPTION", ""),
                section.getString("FOOTER", ""),
                section.getString("THUMBNAIL-URL", ""),
                section.getBoolean("TIMESTAMP", true)
            );
        }

        public EmbedTemplate(
            String color,
            String authorName,
            String authorIconUrl,
            String title,
            String description,
            String footer,
            String thumbnailUrl,
            boolean timestamp
        ) {
            this.color = color == null ? "#5865F2" : color;
            this.authorName = safe(authorName);
            this.authorIconUrl = safe(authorIconUrl);
            this.title = safe(title);
            this.description = safe(description);
            this.footer = safe(footer);
            this.thumbnailUrl = safe(thumbnailUrl);
            this.timestamp = timestamp;
        }

        public boolean blank() {
            return (
                authorName.isBlank() &&
                authorIconUrl.isBlank() &&
                title.isBlank() &&
                description.isBlank() &&
                footer.isBlank() &&
                thumbnailUrl.isBlank()
            );
        }

        private static String safe(String value) {
            return value == null ? "" : value;
        }
    }
}
