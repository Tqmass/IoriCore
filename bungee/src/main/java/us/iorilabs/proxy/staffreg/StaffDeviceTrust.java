package us.iorilabs.proxy.staffreg;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import us.iorilabs.proxy.config.StaffRegConfig;
import us.iorilabs.staffreg.DeviceRecord;
import us.iorilabs.staffreg.DeviceRepo;
import us.iorilabs.staffreg.crypto.StaffPasswordHasher;

final class StaffDeviceTrust {

    private final DeviceRepo devices;
    private final String pepper;

    StaffDeviceTrust(DeviceRepo devices, String pepper) {
        this.devices = devices;
        this.pepper = pepper;
    }

    String hash(String ip) {
        return StaffPasswordHasher.hmacIp(normalize(ip), pepper);
    }

    CompletableFuture<Boolean> trusted(UUID account, String ipHash, StaffRegConfig config) {
        if (!config.trustEnabled() || ipHash.isBlank()) return CompletableFuture.completedFuture(false);
        return devices
            .listForAccount(account)
            .thenApply(list ->
                list.stream().anyMatch(device -> ipHash.equals(device.ipHmac()) && alive(device, config))
            );
    }

    CompletableFuture<Void> remember(UUID account, String ipHash) {
        if (ipHash.isBlank()) return CompletableFuture.completedFuture(null);
        return devices.listForAccount(account).thenCompose(list -> {
            Instant now = Instant.now();
            DeviceRecord record = list
                .stream()
                .filter(device -> ipHash.equals(device.ipHmac()))
                .findFirst()
                .orElseGet(() ->
                    new DeviceRecord().id(UUID.randomUUID()).accountUuid(account).ipHmac(ipHash).firstSeenAt(now)
                );
            return devices.upsert(record.lastSeenAt(now));
        });
    }

    CompletableFuture<Integer> count(UUID account, StaffRegConfig config) {
        return devices.listForAccount(account).thenApply(
            list ->
                (int) list
                    .stream()
                    .filter(device -> alive(device, config))
                    .count()
        );
    }

    CompletableFuture<Void> forget(UUID account) {
        return devices.clear(account);
    }

    static String mask(String ip) {
        String value = normalize(ip);
        int cut = value.contains(":") ? value.indexOf(':', value.indexOf(':') + 1) : value.lastIndexOf('.');
        return cut <= 0 ? "***" : value.substring(0, cut) + ".***";
    }

    private static boolean alive(DeviceRecord device, StaffRegConfig config) {
        if (config.trustExpireDays() <= 0 || device.lastSeenAt() == null) return false;
        return device.lastSeenAt().isAfter(Instant.now().minus(Duration.ofDays(config.trustExpireDays())));
    }

    private static String normalize(String ip) {
        if (ip == null) return "";
        int zone = ip.indexOf('%');
        return (zone >= 0 ? ip.substring(0, zone) : ip).trim();
    }
}
