package us.iorilabs.proxy.staffreg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import us.iorilabs.proxy.logging.ProxyLogger;

final class IpPepper {

    private static final List<String> ENVIRONMENT = List.of(
        "IORI_IP_PEPPER",
        "ROYALCTW_IP_PEPPER",
        "IORI_REDIS_SECRET"
    );
    private static final int BYTES = 32;

    private IpPepper() {}

    static String load(Path dataDirectory, ProxyLogger logger) {
        for (String name : ENVIRONMENT) {
            String value = System.getenv(name);
            if (value != null && !value.isBlank()) return value;
        }

        Path file = dataDirectory.resolve("data").resolve("ip-pepper.key");
        try {
            if (Files.exists(file)) {
                String saved = Files.readString(file).trim();
                if (!saved.isEmpty()) return saved;
            }
            byte[] bytes = new byte[BYTES];
            new SecureRandom().nextBytes(bytes);
            String created = HexFormat.of().formatHex(bytes);
            Files.createDirectories(file.getParent());
            Files.writeString(file, created);
            return created;
        } catch (IOException ex) {
            logger.warn("data/ip-pepper.key could not be used, staff IP hashes are weaker: " + ex.getMessage());
            return "";
        }
    }
}
