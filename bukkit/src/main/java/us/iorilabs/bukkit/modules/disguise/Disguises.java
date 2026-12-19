package us.iorilabs.bukkit.modules.disguise;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// ~ Quién va disfrazado ahora mismo. Lo consultan el chat y los comandos para enseñar el nombre falso.
public final class Disguises {

    public static final String SEE = "ioricore.disguise.see";

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Map<UUID, Disguise> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<String, UUID> BY_NAME = new ConcurrentHashMap<>();

    private Disguises() {}

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    public static Disguise of(UUID id) {
        return id == null ? null : ACTIVE.get(id);
    }

    public static boolean active(UUID id) {
        return id != null && ACTIVE.containsKey(id);
    }

    public static boolean any() {
        return !ACTIVE.isEmpty();
    }

    public static Map<UUID, Disguise> all() {
        return ACTIVE;
    }

    // ~ Nombre con el que lo ven los demás: el del disfraz, o el suyo si no lleva.
    public static String name(Player player) {
        Disguise disguise = ACTIVE.get(player.getUniqueId());
        return disguise == null ? player.getName() : disguise.name();
    }

    public static Player find(String shownName) {
        if (shownName == null) return null;
        UUID id = BY_NAME.get(shownName.toLowerCase(Locale.ROOT));
        return id == null ? null : Bukkit.getPlayer(id);
    }

    public static boolean taken(String name) {
        return name != null && BY_NAME.containsKey(name.toLowerCase(Locale.ROOT));
    }

    static void put(UUID id, Disguise disguise) {
        remove(id);
        ACTIVE.put(id, disguise);
        BY_NAME.put(disguise.name().toLowerCase(Locale.ROOT), id);
    }

    static Disguise remove(UUID id) {
        Disguise old = ACTIVE.remove(id);
        if (old != null) BY_NAME.remove(old.name().toLowerCase(Locale.ROOT), id);
        return old;
    }

    static void clear() {
        ACTIVE.clear();
        BY_NAME.clear();
    }
}
