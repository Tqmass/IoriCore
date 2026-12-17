package us.iorilabs.proxy.player.arrival;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import us.iorilabs.proxy.config.YamlConfig;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;

public final class CountryService {

    private static final String DEFAULT_URL =
        "https://cdn.jsdelivr.net/npm/@ip-location-db/geo-whois-asn-country/geo-whois-asn-country-ipv4-num.csv";
    private static final int MIN_RANGES = 1_000;

    private final ProxyPlatform platform;
    private final ProxyLogger logger;
    private final Path file;
    private volatile Ranges ranges = Ranges.EMPTY;

    public CountryService(ProxyPlatform platform, ProxyLogger logger) {
        this.platform = platform;
        this.logger = logger;
        this.file = platform.dataDirectory().resolve("data").resolve("countries.csv");
    }

    public void load(YamlConfig settings) {
        if (!settings.getBoolean("geo.enabled", true)) {
            ranges = Ranges.EMPTY;
            return;
        }
        String url = settings.getString("geo.url", DEFAULT_URL);
        int updateDays = Math.max(1, settings.getInt("geo.update-days", 30));
        platform.asyncExecutor().execute(() -> refresh(url, updateDays));
    }

    public Optional<String> find(String ip) {
        if (ip == null || ip.isBlank()) return Optional.empty();
        try {
            byte[] bytes = InetAddress.getByName(ip).getAddress();
            if (bytes.length != 4) return Optional.empty();
            long value = 0L;
            for (byte part : bytes) value = (value << 8) | (part & 0xFF);
            return ranges.find(value);
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    public static String displayName(String code, String language) {
        if (code == null || code.isBlank()) return "?";
        String name = new Locale("", code).getDisplayCountry(new Locale(language));
        return name.isBlank() ? code : name;
    }

    private void refresh(String url, int updateDays) {
        try {
            if (stale(updateDays)) download(url);
        } catch (IOException | IllegalArgumentException ex) {
            logger.warn("Country list download failed: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return;
        }

        try {
            if (!Files.exists(file)) return;
            ranges = read(file);
            logger.module("Geo", "Countries ready: &f" + ranges.size() + " &7ranges");
        } catch (IOException | RuntimeException ex) {
            logger.warn("Country list could not be read: " + ex.getMessage());
        }
    }

    private boolean stale(int updateDays) throws IOException {
        if (!Files.exists(file)) return true;
        long age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
        return age > Duration.ofDays(updateDays).toMillis();
    }

    private void download(String url) throws IOException, InterruptedException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling("countries.csv.tmp");
        HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2)).build();
        try {
            int status = client.send(request, HttpResponse.BodyHandlers.ofFile(temporary)).statusCode();
            if (status != 200) throw new IOException("HTTP " + status);
            if (read(temporary).size() < MIN_RANGES) throw new IOException("unexpected file content");
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Ranges read(Path source) throws IOException {
        long[] starts = new long[1 << 16];
        long[] ends = new long[1 << 16];
        String[] codes = new String[1 << 16];
        int size = 0;
        try (BufferedReader reader = Files.newBufferedReader(source)) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] parts = line.split(",");
                if (parts.length != 3) continue;
                if (size == starts.length) {
                    starts = Arrays.copyOf(starts, size * 2);
                    ends = Arrays.copyOf(ends, size * 2);
                    codes = Arrays.copyOf(codes, size * 2);
                }
                starts[size] = Long.parseLong(parts[0]);
                ends[size] = Long.parseLong(parts[1]);
                codes[size++] = parts[2].trim().intern();
            }
        }
        return new Ranges(Arrays.copyOf(starts, size), Arrays.copyOf(ends, size), Arrays.copyOf(codes, size));
    }

    private record Ranges(long[] starts, long[] ends, String[] codes) {
        private static final Ranges EMPTY = new Ranges(new long[0], new long[0], new String[0]);

        private int size() {
            return starts.length;
        }

        private Optional<String> find(long address) {
            int index = Arrays.binarySearch(starts, address);
            if (index < 0) index = -index - 2;
            return index < 0 || address > ends[index] ? Optional.empty() : Optional.of(codes[index]);
        }
    }
}
