package us.iorilabs.bukkit.util;

import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class PlaceholderApiBridge {

    private static volatile Method setPlaceholders;

    private PlaceholderApiBridge() {}

    private static Method method() {
        Plugin papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        if (papi == null || !papi.isEnabled()) return null;

        Method cached = setPlaceholders;
        if (cached != null) return cached;
        try {
            cached = Class.forName("me.clip.placeholderapi.PlaceholderAPI").getMethod(
                "setPlaceholders",
                Player.class,
                String.class
            );
            setPlaceholders = cached;
            return cached;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    public static String set(Player player, String text) {
        if (player == null || text == null || text.isEmpty() || !text.contains("%")) return text == null ? "" : text;
        Method method = method();
        if (method == null) return text;
        try {
            Object result = method.invoke(null, player, text);
            return result == null ? text : String.valueOf(result);
        } catch (ReflectiveOperationException ignored) {
            return text;
        }
    }
}
