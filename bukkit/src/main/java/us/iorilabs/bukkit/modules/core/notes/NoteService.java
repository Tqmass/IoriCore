package us.iorilabs.bukkit.modules.core.notes;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.storage.StoragePaths;

public final class NoteService {

    public static final String PERMISSION = "ioricore.staff.note";
    public static final int MAX_NOTES = 30;

    private final IoriCorePlugin plugin;
    private final File file;
    private final Map<String, List<PlayerNote>> notes = new HashMap<>();

    public NoteService(IoriCorePlugin plugin) {
        this.plugin = plugin;
        this.file = StoragePaths.server(plugin, "notes.yml");
        load();
    }

    public List<PlayerNote> list(String player) {
        List<PlayerNote> list = notes.get(key(player));
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    public boolean add(String player, PlayerNote note) {
        List<PlayerNote> list = notes.computeIfAbsent(key(player), name -> new ArrayList<>());
        if (list.size() >= MAX_NOTES) return false;
        list.add(note);
        save();
        return true;
    }

    public PlayerNote remove(String player, int number) {
        List<PlayerNote> list = notes.get(key(player));
        if (list == null || number < 1 || number > list.size()) return null;
        PlayerNote removed = list.remove(number - 1);
        if (list.isEmpty()) notes.remove(key(player));
        save();
        return removed;
    }

    private static String key(String player) {
        return player.toLowerCase(Locale.ROOT);
    }

    // ~ Los nombres de Bedrock llevan punto: con el separador por defecto se partirían en sub-secciones.
    private static YamlConfiguration yaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        return yaml;
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = yaml();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed to load player notes · kept as notes.broken.yml", ex);
            file.renameTo(new File(file.getParentFile(), "notes.broken.yml"));
            return;
        }

        for (String player : yaml.getKeys(false)) {
            List<PlayerNote> list = new ArrayList<>();
            for (Map<?, ?> raw : yaml.getMapList(player)) {
                Object text = raw.get("TEXT");
                if (text == null) continue;
                long at = raw.get("AT") instanceof Number number ? number.longValue() : 0L;
                list.add(new PlayerNote(String.valueOf(raw.get("AUTHOR")), at, text.toString()));
            }
            if (!list.isEmpty()) notes.put(key(player), list);
        }
    }

    private void save() {
        YamlConfiguration yaml = yaml();
        for (Map.Entry<String, List<PlayerNote>> entry : notes.entrySet()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (PlayerNote note : entry.getValue()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("AUTHOR", note.author());
                row.put("AT", note.at());
                row.put("TEXT", note.text());
                rows.add(row);
            }
            yaml.set(entry.getKey(), rows);
        }

        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed to save player notes", ex);
        }
    }
}
