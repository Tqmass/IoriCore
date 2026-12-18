package us.iorilabs.bukkit.storage;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

// ~ Mapa de la carpeta del plugin:
// ~   data/players/<Nick>-<uuid>/   todo lo de un jugador (homes, ajustes, saldo, tags...)
// ~   data/server/                  lo del servidor (spawn, warps, kits, sanciones)
// ~   data/staff/                   cuentas e inventarios del staff
// ~   logs/                         registros de chat y comandos
public final class StoragePaths {

    private static final Map<UUID, File> PLAYER_DIRS = new ConcurrentHashMap<>();
    private static volatile boolean indexed;

    private StoragePaths() {}

    public static File server(JavaPlugin plugin, String... segments) {
        return join(new File(plugin.getDataFolder(), "data/server"), segments);
    }

    public static File staff(JavaPlugin plugin, String... segments) {
        return join(new File(plugin.getDataFolder(), "data/staff"), segments);
    }

    public static File logs(JavaPlugin plugin, String... segments) {
        return join(new File(plugin.getDataFolder(), "logs"), segments);
    }

    public static File playerDataFile(JavaPlugin plugin, UUID uuid, String fileName) {
        return playerDataFile(plugin.getDataFolder(), uuid, fileName);
    }

    public static File playerDataFile(JavaPlugin plugin, String name, UUID uuid, String fileName) {
        return new File(playerDir(plugin.getDataFolder(), name, uuid), fileName);
    }

    public static File playerDataFile(File dataFolder, UUID uuid, String fileName) {
        return new File(playerDir(dataFolder, null, uuid), fileName);
    }

    private static File playerDir(File dataFolder, String name, UUID uuid) {
        File root = new File(dataFolder, "data/players");
        index(root);
        return PLAYER_DIRS.computeIfAbsent(uuid, id -> new File(root, folderName(name, id)));
    }

    private static void index(File root) {
        if (indexed) return;
        synchronized (PLAYER_DIRS) {
            if (indexed) return;
            File[] children = root.listFiles(File::isDirectory);
            if (children != null) {
                for (File child : children) {
                    UUID owner = ownerOf(child.getName());
                    if (owner != null) PLAYER_DIRS.put(owner, child);
                }
            }
            indexed = true;
        }
    }

    private static UUID ownerOf(String folder) {
        if (folder.length() < 36) return null;
        try {
            return UUID.fromString(folder.substring(folder.length() - 36));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String folderName(String name, UUID uuid) {
        String known = name == null || name.isEmpty() ? Bukkit.getOfflinePlayer(uuid).getName() : name;
        if (known == null || known.isEmpty()) return uuid.toString();
        return known.replaceAll("[^a-zA-Z0-9_\\-]", "_") + "-" + uuid;
    }

    public static void migrateIfPresent(File oldPath, File newPath) {
        if (oldPath == null || newPath == null || !oldPath.exists() || newPath.exists()) return;

        File parent = newPath.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        oldPath.renameTo(newPath);
    }

    private static File join(File base, String... segments) {
        File out = base;
        for (String segment : segments) out = new File(out, segment);
        return out;
    }
}
