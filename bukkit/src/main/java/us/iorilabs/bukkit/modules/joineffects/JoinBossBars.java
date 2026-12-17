package us.iorilabs.bukkit.modules.joineffects;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import us.iorilabs.bukkit.IoriCorePlugin;

// ~ La barra de jefe de la API solo existe desde 1.9; en 1.8 el paso se omite.
@RequiredArgsConstructor
final class JoinBossBars {

    private static final long STEP_TICKS = 5L;

    private final IoriCorePlugin plugin;
    private final Set<Object> bars = ConcurrentHashMap.newKeySet();

    void show(Player player, String text, String color, int seconds) {
        try {
            Class<?> barType = Class.forName("org.bukkit.boss.BossBar");
            Object bar = create(text, color);
            barType.getMethod("addPlayer", Player.class).invoke(bar, player);
            bars.add(bar);
            drain(player, bar, barType.getMethod("setProgress", double.class), seconds * 20L);
        } catch (ReflectiveOperationException ignored) {}
    }

    void clear() {
        bars.forEach(this::remove);
    }

    private void drain(Player player, Object bar, Method progress, long duration) {
        new BukkitRunnable() {
            private long elapsed;

            @Override
            public void run() {
                elapsed += STEP_TICKS;
                if (elapsed >= duration || !player.isOnline() || !bars.contains(bar)) {
                    remove(bar);
                    cancel();
                    return;
                }
                try {
                    progress.invoke(bar, 1D - (double) elapsed / duration);
                } catch (ReflectiveOperationException ex) {
                    remove(bar);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, STEP_TICKS, STEP_TICKS);
    }

    private void remove(Object bar) {
        if (!bars.remove(bar)) return;
        try {
            Class.forName("org.bukkit.boss.BossBar").getMethod("removeAll").invoke(bar);
        } catch (ReflectiveOperationException ignored) {}
    }

    private static Object create(String text, String color) throws ReflectiveOperationException {
        Class<?> colors = Class.forName("org.bukkit.boss.BarColor");
        Class<?> styles = Class.forName("org.bukkit.boss.BarStyle");
        Class<?> flags = Class.forName("org.bukkit.boss.BarFlag");
        Object noFlags = Array.newInstance(flags, 0);
        return Bukkit.class
            .getMethod("createBossBar", String.class, colors, styles, noFlags.getClass())
            .invoke(null, text, constant(colors, color, "BLUE"), constant(styles, "SOLID", "SOLID"), noFlags);
    }

    private static Object constant(Class<?> type, String name, String fallback) throws ReflectiveOperationException {
        try {
            return type.getField(name.toUpperCase(Locale.ROOT)).get(null);
        } catch (NoSuchFieldException ex) {
            return type.getField(fallback).get(null);
        }
    }
}
