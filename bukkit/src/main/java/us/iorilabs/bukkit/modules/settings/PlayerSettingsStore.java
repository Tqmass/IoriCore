package us.iorilabs.bukkit.modules.settings;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.profile.PlayerProfileStore;
import us.iorilabs.bukkit.storage.StoragePaths;

public final class PlayerSettingsStore {

    private static final String PREFIX = "settings.";

    private final IoriCorePlugin plugin;
    private final Logger logger;
    private final Map<UUID, PlayerSettings> cache = new ConcurrentHashMap<>();

    public PlayerSettingsStore(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public PlayerSettings get(UUID uuid) {
        if (uuid == null) return new PlayerSettings(UUID.randomUUID());
        return cache.computeIfAbsent(uuid, this::load);
    }

    public String cachedLanguage(UUID uuid) {
        PlayerSettings settings = uuid == null ? null : cache.get(uuid);
        return settings == null ? null : settings.language();
    }

    public boolean soundsEnabled(UUID uuid) {
        PlayerSettings settings = uuid == null ? null : cache.get(uuid);
        return settings == null || settings.sounds();
    }

    public void save(PlayerSettings settings) {
        if (settings == null || settings.uuid() == null) return;
        cache.put(settings.uuid(), settings);
        if (profile().active()) {
            profile().setAll(settings.uuid(), fields(settings));
            return;
        }

        File file = StoragePaths.playerDataFile(plugin, settings.uuid(), "settings.yml");
        FileConfiguration yaml = new YamlConfiguration();
        yaml.set("sounds", settings.sounds());
        yaml.set("language", settings.language());
        yaml.set("scoreboard", settings.scoreboard());
        yaml.set("scoreboard-style", settings.scoreboardStyle());
        yaml.set("join-effect", settings.joinEffect());
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            logger.warning("Failed saving core player settings for " + settings.uuid() + ": " + ex.getMessage());
        }
    }

    public void unload(UUID uuid) {
        if (uuid == null) return;
        PlayerSettings settings = cache.remove(uuid);
        if (settings != null) save(settings);
    }

    private PlayerSettings load(UUID uuid) {
        PlayerSettings settings = new PlayerSettings(uuid);
        PlayerProfileStore profile = profile();
        if (profile.active() && profile.hasAny(uuid, PREFIX)) {
            settings.sounds(flag(profile.get(uuid, PREFIX + "sounds")));
            settings.language(profile.get(uuid, PREFIX + "language"));
            settings.scoreboard(flag(profile.get(uuid, PREFIX + "scoreboard")));
            settings.scoreboardStyle(profile.get(uuid, PREFIX + "scoreboard-style"));
            settings.joinEffect(profile.get(uuid, PREFIX + "join-effect"));
            return settings;
        }

        File file = StoragePaths.playerDataFile(plugin, uuid, "settings.yml");
        if (!file.exists()) return settings;

        FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        settings.sounds(yaml.getBoolean("sounds", true));
        settings.language(yaml.getString("language", null));
        settings.scoreboard(yaml.getBoolean("scoreboard", true));
        settings.scoreboardStyle(yaml.getString("scoreboard-style", null));
        settings.joinEffect(yaml.getString("join-effect", null));
        if (profile.active()) profile.setAll(uuid, fields(settings));
        return settings;
    }

    private PlayerProfileStore profile() {
        return plugin.profiles();
    }

    private static boolean flag(String raw) {
        return raw == null || !raw.equals("false");
    }

    private static Map<String, String> fields(PlayerSettings settings) {
        Map<String, String> fields = new java.util.HashMap<>();
        fields.put(PREFIX + "sounds", String.valueOf(settings.sounds()));
        fields.put(PREFIX + "language", settings.language());
        fields.put(PREFIX + "scoreboard", String.valueOf(settings.scoreboard()));
        fields.put(PREFIX + "scoreboard-style", settings.scoreboardStyle());
        fields.put(PREFIX + "join-effect", settings.joinEffect());
        return fields;
    }
}
