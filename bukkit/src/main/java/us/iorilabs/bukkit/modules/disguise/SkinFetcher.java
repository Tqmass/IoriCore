package us.iorilabs.bukkit.modules.disguise;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// ~ Pide a Mojang la skin firmada de una cuenta premium. Bloquea: llamar siempre fuera del hilo principal.
final class SkinFetcher {

    private static final String UUID_URL = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String PROFILE_URL = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SIGNATURE = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"");
    private static final int TIMEOUT_MILLIS = 5000;
    private static final long CACHE_MILLIS = 60 * 60 * 1000L;

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    Skin fetch(String owner) {
        String key = owner.toLowerCase(Locale.ROOT);
        Cached cached = cache.get(key);
        if (cached != null && cached.until > System.currentTimeMillis()) return cached.skin;

        Skin skin = download(owner);
        if (skin != null) cache.put(key, new Cached(skin, System.currentTimeMillis() + CACHE_MILLIS));
        return skin;
    }

    private Skin download(String owner) {
        try {
            String id = first(ID, get(UUID_URL + owner));
            if (id == null) return null;
            String profile = get(PROFILE_URL + id + "?unsigned=false");
            String value = first(VALUE, profile);
            return value == null ? null : new Skin(value, first(SIGNATURE, profile));
        } catch (Exception ex) {
            return null;
        }
    }

    private String first(Pattern pattern, String body) {
        if (body == null) return null;
        Matcher matcher = pattern.matcher(body);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String get(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("User-Agent", "IoriCore");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private record Cached(Skin skin, long until) {}
}
