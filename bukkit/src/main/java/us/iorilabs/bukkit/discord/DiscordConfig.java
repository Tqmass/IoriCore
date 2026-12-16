package us.iorilabs.bukkit.discord;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

@Getter
@Accessors(fluent = true)
public final class DiscordConfig {

    private final boolean enabled;
    private final boolean bridgeEnabled;
    private final int codeTtlSeconds;
    private final int cooldownSeconds;
    private final int redeemCooldownSeconds;
    private final boolean remoteCommandsEnabled;
    private final Set<String> remoteCommandsAllowed;

    public DiscordConfig(FileConfiguration source) {
        FileConfiguration yaml = source == null ? new YamlConfiguration() : source;
        this.enabled = yaml.getBoolean("ENABLED", false);
        this.bridgeEnabled = yaml.getBoolean("BRIDGE.ENABLED", true);
        this.codeTtlSeconds = Math.max(60, yaml.getInt("SYNC.CODE-TTL-SECONDS", 300));
        this.cooldownSeconds = Math.max(0, yaml.getInt("SYNC.COOLDOWN-SECONDS", 30));
        this.redeemCooldownSeconds = Math.max(1, yaml.getInt("SYNC.REDEEM-COOLDOWN-SECONDS", 5));
        this.remoteCommandsEnabled = yaml.getBoolean("REMOTE-COMMANDS.ENABLED", false);
        this.remoteCommandsAllowed = yaml
            .getStringList("REMOTE-COMMANDS.ALLOWED")
            .stream()
            .map(value -> value.trim().toLowerCase(Locale.ROOT))
            .filter(value -> !value.isEmpty())
            .collect(Collectors.toUnmodifiableSet());
    }
}
