package us.iorilabs.proxy.analytics;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import us.iorilabs.proxy.config.AnalyticsConfig;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;

public final class AnalyticsService {

    private static final String TASK = "ioriproxy-analytics";
    private static final int SAVE_MINUTES = 5;

    private final ProxyPlatform platform;
    private final StorageService storage;
    private final AnalyticsConfig config;
    private final ProxyLogger logger;
    private final String proxyId;
    private final AtomicLong joinCount = new AtomicLong();
    private final AtomicLong pendingJoins = new AtomicLong();
    private final AtomicInteger dayPeak = new AtomicInteger();
    private final AtomicInteger peakCount = new AtomicInteger();
    private int minutes;
    private volatile LocalDate lastPersistDay = LocalDate.now(ZoneOffset.UTC);

    public AnalyticsService(
        ProxyPlatform platform,
        StorageService storage,
        AnalyticsConfig config,
        ProxyLogger logger,
        String proxyId
    ) {
        this.platform = platform;
        this.storage = storage;
        this.config = config;
        this.logger = logger;
        this.proxyId = proxyId;
        platform.runTimer(this::tick, 60_000L, 60_000L, TASK);
    }

    public void recordJoin() {
        joinCount.incrementAndGet();
        pendingJoins.incrementAndGet();
    }

    public void recordOnlineCount(int online) {
        peakCount.accumulateAndGet(online, Math::max);
        dayPeak.accumulateAndGet(online, Math::max);
    }

    public long joins() {
        return joinCount.get();
    }

    public int peakOnline() {
        return peakCount.get();
    }

    public String summary() {
        return "joins=" + joinCount.get() + ", peak=" + peakCount.get();
    }

    public void persistDay(LocalDate day) {
        if (!storage.isConnected()) return;

        long joins = pendingJoins.getAndSet(0L);
        int peak = dayPeak.get();
        if (joins == 0L && peak == 0) return;
        storage.mysql().ifPresent(mysql -> {
            try {
                mysql.call(connection -> {
                    try {
                        upsertDay(connection, day, joins, peak);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }

                    return null;
                });
            } catch (Exception ex) {
                pendingJoins.addAndGet(joins);
                logger.warn("Analytics save failed: " + ex.getMessage());
            }
        });
    }

    public void shutdown() {
        platform.cancelTask(TASK);
        if (config.persistDailySql()) persistDay(lastPersistDay);
    }

    private void tick() {
        recordOnlineCount(platform.onlinePlayers().size());
        if (!config.persistDailySql() || !storage.isConnected()) return;

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        boolean newDay = !today.equals(lastPersistDay);
        if (!newDay && ++minutes % SAVE_MINUTES != 0) return;

        LocalDate day = lastPersistDay;
        lastPersistDay = today;
        platform.asyncExecutor().execute(() -> {
            persistDay(day);
            if (newDay) dayPeak.set(platform.onlinePlayers().size());
        });
    }

    private void upsertDay(Connection connection, LocalDate day, long joinDelta, int peak) throws Exception {
        try (
            PreparedStatement ps = connection.prepareStatement(
                """
                INSERT INTO ip_analytics (stat_day, proxy_id, joins, peak_online)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                  joins = joins + ?,
                  peak_online = CASE WHEN peak_online > ? THEN peak_online ELSE ? END
                """
            )
        ) {
            ps.setDate(1, java.sql.Date.valueOf(day));
            ps.setString(2, proxyId);
            ps.setLong(3, joinDelta);
            ps.setInt(4, peak);
            ps.setLong(5, joinDelta);
            ps.setInt(6, peak);
            ps.setInt(7, peak);
            ps.executeUpdate();
        }
    }
}
