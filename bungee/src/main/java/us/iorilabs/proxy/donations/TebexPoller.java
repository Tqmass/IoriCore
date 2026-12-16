package us.iorilabs.proxy.donations;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.config.DonationsConfig;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;

@RequiredArgsConstructor
public final class TebexPoller {

    private static final String TASK = "ioriproxy-tebex";
    private static final String ID_PREFIX = "tebex:";
    private static final URI PAYMENTS = URI.create("https://plugin.tebex.io/payments?limit=50");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    private final ProxyPlatform platform;
    private final ProxyLogger logger;
    private final DonationService donations;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile DonationsConfig config;
    private volatile boolean failing;

    public void start(DonationsConfig config) {
        stop();
        this.config = config;
        if (!config.tebexEnabled()) return;
        if (config.tebexSecret().isBlank()) {
            logger.warn("donations.yml: TEBEX is enabled but SECRET is empty");
            return;
        }
        if (!donations.persistent()) {
            logger.warn("donations.yml: TEBEX needs a database (database.yml) to remember announced purchases");
            return;
        }
        long period = config.tebexIntervalSeconds() * 1000L;
        platform.runTimer(() -> platform.asyncExecutor().execute(this::poll), 5_000L, period, TASK);
    }

    public void stop() {
        platform.cancelTask(TASK);
    }

    private void poll() {
        if (!running.compareAndSet(false, true)) return;
        try {
            HttpRequest request = HttpRequest.newBuilder(PAYMENTS)
                .timeout(TIMEOUT)
                .header("X-Tebex-Secret", config.tebexSecret())
                .header("Accept", "application/json")
                .GET()
                .build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                failed("HTTP " + response.statusCode());
                return;
            }
            read(response.body(), config).forEach(payment -> {
                if (payment.complete()) donations.purchase(payment.purchase());
                else donations.refunded(payment.purchase().id());
            });
            failing = false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            failed(ex.getClass().getSimpleName());
        } finally {
            running.set(false);
        }
    }

    public static List<Payment> read(String json, DonationsConfig config) {
        JsonArray array = JsonParser.parseString(json).getAsJsonArray();
        List<Payment> out = new ArrayList<>();
        for (int i = array.size() - 1; i >= 0; i--) {
            JsonObject payment = array.get(i).getAsJsonObject();
            String amount = text(payment, "amount");
            String mode = config.tebexMode();
            List<String> packages = new ArrayList<>();
            if (payment.has("packages") && payment.get("packages").isJsonArray()) {
                for (JsonElement element : payment.getAsJsonArray("packages")) {
                    JsonObject pack = element.getAsJsonObject();
                    packages.add(text(pack, "name"));
                    mode = config.tebexPackageMode(text(pack, "id"), mode);
                }
            }
            Purchase purchase = new Purchase(
                ID_PREFIX + text(payment, "id"),
                text(object(payment, "player"), "name"),
                String.join(", ", packages),
                amount + text(object(payment, "currency"), "symbol"),
                Purchase.cents(amount),
                mode,
                date(text(payment, "date"))
            );
            out.add(new Payment(purchase, "complete".equalsIgnoreCase(text(payment, "status"))));
        }
        return out;
    }

    private void failed(String reason) {
        if (!failing) logger.warn("Tebex could not be read (" + reason + ") · retrying");
        failing = true;
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static String text(JsonObject parent, String key) {
        return parent.has(key) && parent.get(key).isJsonPrimitive() ? parent.get(key).getAsString() : "";
    }

    private static long date(String raw) {
        try {
            return OffsetDateTime.parse(raw.replaceFirst("([+-]\\d{2})(\\d{2})$", "$1:$2")).toInstant().toEpochMilli();
        } catch (DateTimeParseException ex) {
            return 0L;
        }
    }

    public record Payment(Purchase purchase, boolean complete) {}
}
