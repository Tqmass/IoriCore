package us.iorilabs.bukkit.modules.joineffects;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import org.bukkit.Color;
import org.bukkit.Location;
import us.iorilabs.bukkit.fx.ParticleService;
import us.iorilabs.bukkit.fx.ParticleStyle;

@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum JoinEffect {
    FIREWORK(20, (fx, base, tick, colors) -> {
        if (tick % 5 == 0) fx.spawn(at(base, 0, 1.2, 0), ParticleStyle.SPARK, 40, 0.2, 0.2);
    }),
    SMOKE(30, (fx, base, tick, colors) -> ring(fx, base, ParticleStyle.SMOKE, 1.0, 0.1 + tick * 0.05, 6, tick * 0.2)),
    HEARTS(40, (fx, base, tick, colors) -> {
        if (tick % 4 == 0) ring(fx, base, ParticleStyle.HEART, 0.9, 1.0 + tick * 0.03, 3, tick * 0.3);
    }),
    LIGHTNING(1, (fx, base, tick, colors) -> base.getWorld().strikeLightningEffect(base)),
    ENCHANT(50, (fx, base, tick, colors) -> fx.spawn(at(base, 0, 1.6, 0), ParticleStyle.ENCHANT, 12, 0.6, 0.8)),
    PORTAL(50, (fx, base, tick, colors) -> {
        ring(fx, base, ParticleStyle.PORTAL, 1.1, (tick % 25) * 0.09, 8, tick * 0.25);
    }),
    NOTE(40, (fx, base, tick, colors) -> {
        if (tick % 3 == 0) fx.spawn(at(base, random(1.2), 1.0 + random(0.9), random(1.2)), ParticleStyle.NOTE, 1, 0, 1);
    }),
    STORM(60, (fx, base, tick, colors) -> {
        fx.spawn(at(base, 0, 3.2, 0), ParticleStyle.CLOUD, 5, 0.6, 0);
        fx.spawn(at(base, 0, 3.0, 0), ParticleStyle.RAIN, 4, 0.6, 0);
        if (tick == 30) base.getWorld().strikeLightningEffect(base);
    }),
    DRAGON(50, (fx, base, tick, colors) -> {
        double angle = tick * 0.35;
        double radius = 1.6 - tick * 0.02;
        point(fx, base, ParticleStyle.DRAGON, radius, angle, tick * 0.05);
        point(fx, base, ParticleStyle.DRAGON, radius, angle + Math.PI, tick * 0.05);
    }),
    TOTEM(30, (fx, base, tick, colors) -> fx.spawn(at(base, 0, 1.1, 0), ParticleStyle.TOTEM, 10, 0.4, 0.4)),
    FROST(50, (fx, base, tick, colors) -> {
        ring(fx, base, ParticleStyle.SNOW, 1.2, 2.4 - tick * 0.045, 5, tick * 0.3);
        dustRing(fx, base, Color.fromRGB(0xBFEFFF), 1.2, 0.1, 6, tick * 0.2);
    }),
    RAINBOW(60, (fx, base, tick, colors) -> {
        for (int i = 0; i < 12; i++) {
            double angle = (Math.PI * i) / 11;
            for (int band = 0; band < 4; band++) {
                double radius = 1.4 + band * 0.14;
                Color color = hue(band / 5F + tick * 0.01F);
                fx.dust(at(base, Math.cos(angle) * radius, 0.6 + Math.sin(angle) * radius, 0), color, 1F);
            }
        }
    }),
    SAKURA(60, (fx, base, tick, colors) -> {
        for (int i = 0; i < 4; i++) {
            Color color = i % 2 == 0 ? Color.fromRGB(0xFFB7D5) : Color.fromRGB(0xFF8FBF);
            double fall = 2.8 - ((tick + i * 15) % 60) * 0.045;
            fx.dust(at(base, random(1.5), fall, random(1.5)), color, 1.2F);
        }
        if (tick % 6 == 0) fx.spawn(at(base, 0, 2.6, 0), ParticleStyle.PETAL, 1, 0.8, 0);
    }),
    CHAKRA(60, (fx, base, tick, colors) -> {
        for (int level = 0; level < 7; level++) {
            double angle = tick * 0.25 + level * 0.9;
            Color color = hue(level / 7F);
            double height = 0.2 + level * 0.3;
            fx.dust(at(base, Math.cos(angle) * 0.8, height, Math.sin(angle) * 0.8), color, 1F);
            fx.dust(at(base, -Math.cos(angle) * 0.8, height, -Math.sin(angle) * 0.8), color, 1F);
        }
    }),
    AURA_BURST(30, (fx, base, tick, colors) -> {
        Color color = pick(colors, tick / 6, Color.fromRGB(0xFFD54A));
        dustRing(fx, base, color, 0.4 + tick * 0.1, 0.15, 18, 0);
        if (tick % 5 == 0) fx.spawn(at(base, 0, 1, 0), ParticleStyle.GLOW, 8, 0.2, 0.12);
    }),
    HOLOGRAM(60, (fx, base, tick, colors) -> {
        Color color = pick(colors, 0, Color.fromRGB(0x38E8FF));
        double scan = Math.abs((tick % 40) - 20) / 20D;
        dustRing(fx, base, color, 0.8, scan * 2.1, 14, 0);
        dustRing(fx, base, color, 0.9, 0.05, 6, tick * 0.1);
        dustRing(fx, base, color, 0.9, 2.15, 6, -tick * 0.1);
    }),
    NEON(60, (fx, base, tick, colors) -> {
        double angle = tick * 0.4;
        double height = (tick % 30) * 0.07;
        Color first = pick(colors, 0, Color.fromRGB(0xFF2BD6));
        Color second = pick(colors, 1, Color.fromRGB(0x2BFFF2));
        for (int i = 0; i < 3; i++) {
            double turn = angle + i * 0.13;
            fx.dust(at(base, Math.cos(turn), height, Math.sin(turn)), first, 1.2F);
            fx.dust(at(base, -Math.cos(turn), height, -Math.sin(turn)), second, 1.2F);
        }
    });

    private final int duration;
    private final Frame frame;

    public static JoinEffect of(String name) {
        try {
            return valueOf(name.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Location at(Location base, double x, double y, double z) {
        return base.clone().add(x, y, z);
    }

    private static double random(double range) {
        return ThreadLocalRandom.current().nextDouble(-range, range);
    }

    private static Color hue(float hue) {
        return Color.fromRGB(java.awt.Color.HSBtoRGB(hue, 0.85F, 1F) & 0xFFFFFF);
    }

    private static Color pick(List<Color> colors, int index, Color fallback) {
        return colors.isEmpty() ? fallback : colors.get(index % colors.size());
    }

    private static void point(
        ParticleService fx,
        Location base,
        ParticleStyle style,
        double radius,
        double angle,
        double height
    ) {
        fx.spawn(at(base, Math.cos(angle) * radius, height, Math.sin(angle) * radius), style, 1, 0, 0);
    }

    private static void ring(
        ParticleService fx,
        Location base,
        ParticleStyle style,
        double radius,
        double height,
        int points,
        double turn
    ) {
        for (int i = 0; i < points; i++) point(fx, base, style, radius, turn + (Math.PI * 2 * i) / points, height);
    }

    private static void dustRing(
        ParticleService fx,
        Location base,
        Color color,
        double radius,
        double height,
        int points,
        double turn
    ) {
        for (int i = 0; i < points; i++) {
            double angle = turn + (Math.PI * 2 * i) / points;
            fx.dust(at(base, Math.cos(angle) * radius, height, Math.sin(angle) * radius), color, 1F);
        }
    }

    @FunctionalInterface
    public interface Frame {
        void draw(ParticleService fx, Location base, int tick, List<Color> colors);
    }
}
