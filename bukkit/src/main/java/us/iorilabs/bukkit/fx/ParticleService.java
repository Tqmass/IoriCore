package us.iorilabs.bukkit.fx;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Color;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.World;

public final class ParticleService {

    private static final int LEGACY_RADIUS = 32;

    private final Map<ParticleStyle, Optional<Object>> resolved = new ConcurrentHashMap<>();
    private final Class<?> particleType;
    private final Method spawn;
    private final Constructor<?> dustOptions;
    private final Object dust;

    public ParticleService() {
        particleType = find("org.bukkit.Particle");
        spawn = particleType == null ? null : spawnMethod();
        dustOptions = dustConstructor();
        dust = particleType == null ? null : constant("DUST", "REDSTONE");
    }

    public void spawn(Location at, ParticleStyle style, int count, double spread, double speed) {
        Object particle = resolved.computeIfAbsent(style, this::resolve).orElse(null);
        if (particle == null) return;
        if (particle instanceof Effect effect) {
            at.getWorld()
                .spigot()
                .playEffect(
                    at,
                    effect,
                    0,
                    0,
                    (float) spread,
                    (float) spread,
                    (float) spread,
                    (float) speed,
                    count,
                    LEGACY_RADIUS
                );
            return;
        }
        invoke(at, particle, count, spread, spread, spread, speed, null);
    }

    public void dust(Location at, Color color, float size) {
        if (particleType == null) {
            at.getWorld()
                .spigot()
                .playEffect(
                    at,
                    Effect.COLOURED_DUST,
                    0,
                    0,
                    channel(color.getRed()),
                    color.getGreen() / 255F,
                    color.getBlue() / 255F,
                    1F,
                    0,
                    LEGACY_RADIUS
                );
            return;
        }
        if (dust == null) return;
        if (dustOptions == null) {
            invoke(at, dust, 0, channel(color.getRed()), color.getGreen() / 255D, color.getBlue() / 255D, 1D, null);
            return;
        }
        try {
            invoke(at, dust, 1, 0D, 0D, 0D, 0D, dustOptions.newInstance(color, size));
        } catch (ReflectiveOperationException ignored) {}
    }

    // ~ En 1.8-1.12 un rojo de 0 exacto se pinta rojo: hace falta un valor mínimo.
    private static float channel(int red) {
        return Math.max(red / 255F, 0.001F);
    }

    private void invoke(
        Location at,
        Object particle,
        int count,
        double x,
        double y,
        double z,
        double extra,
        Object data
    ) {
        if (spawn == null || at.getWorld() == null) return;
        try {
            spawn.invoke(at.getWorld(), particle, at, count, x, y, z, extra, data);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {}
    }

    private Optional<Object> resolve(ParticleStyle style) {
        if (particleType != null) return Optional.ofNullable(constant(style.modern()));
        try {
            return Optional.of(Effect.valueOf(style.legacy()));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private Object constant(String... names) {
        for (String name : names) {
            try {
                Object particle = particleType.getField(name).get(null);
                Object data = particleType.getMethod("getDataType").invoke(particle);
                if (data == Void.class || "DUST".equals(name) || "REDSTONE".equals(name)) return particle;
            } catch (ReflectiveOperationException ignored) {}
        }
        return null;
    }

    private Method spawnMethod() {
        try {
            return World.class.getMethod(
                "spawnParticle",
                particleType,
                Location.class,
                int.class,
                double.class,
                double.class,
                double.class,
                double.class,
                Object.class
            );
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    private static Constructor<?> dustConstructor() {
        Class<?> options = find("org.bukkit.Particle$DustOptions");
        try {
            return options == null ? null : options.getConstructor(Color.class, float.class);
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    private static Class<?> find(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException ex) {
            return null;
        }
    }
}
