package us.iorilabs.bukkit.storage;

import org.bukkit.configuration.file.FileConfiguration;
import us.iorilabs.api.storage.SqlStorage;
import us.iorilabs.api.storage.StorageBackend;

public final class StorageMode {

    private StorageMode() {}

    public static boolean sql(FileConfiguration settings, String path, SqlStorage storage) {
        String mode = settings == null ? "AUTO" : settings.getString(path, "AUTO").trim();
        if (mode.equalsIgnoreCase("AUTO")) return storage != null && storage.backend() == StorageBackend.MYSQL;
        return mode.equalsIgnoreCase("SQL");
    }
}
