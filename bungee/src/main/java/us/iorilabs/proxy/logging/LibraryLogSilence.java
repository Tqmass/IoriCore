package us.iorilabs.proxy.logging;

import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

public final class LibraryLogSilence {

    private static final String[] LOGGERS = { "com.zaxxer.hikari", "org.h2", "redis.clients.jedis" };

    private LibraryLogSilence() {}

    public static void apply() {
        silenceLog4j();
        silenceJul();
    }

    private static void silenceLog4j() {
        try {
            Class<?> levelClass = Class.forName("org.apache.logging.log4j.Level");
            Object warn = levelClass.getField("WARN").get(null);
            Class<?> configurator = Class.forName("org.apache.logging.log4j.core.config.Configurator");
            var setLevel = configurator.getMethod("setLevel", String.class, levelClass);

            for (String name : LOGGERS) {
                setLevel.invoke(null, name, warn);
            }
        } catch (ReflectiveOperationException ignored) {
            // Velocity always has Log4j2; if not, skip.
        }
    }

    private static void silenceJul() {
        if (LogManager.getLogManager().getClass() != LogManager.class) return;

        for (String name : LOGGERS) {
            Logger.getLogger(name).setLevel(Level.WARNING);
        }
    }
}
