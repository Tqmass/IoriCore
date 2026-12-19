package us.iorilabs.proxy.player.arrival;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.PlayerData;
import us.iorilabs.proxy.player.PlayerDataService;
import us.iorilabs.proxy.player.ProxyPlayer;

@RequiredArgsConstructor
public final class PlayerArrivalService {

    private final ProxyPlatform platform;
    private final PlayerDataService players;
    private final CountryService countries;
    private final ProxyLogger logger;

    public void join(ProxyPlayer player, String ip) {
        players.forget(player.uuid());
        platform.asyncExecutor().execute(() -> {
            try {
                PlayerData joined = new PlayerData(player.uuid(), player.name());
                joined.touchJoin(player.name(), ip, System.currentTimeMillis());
                joined.country(countries.find(ip).orElse(null));
                Optional<String> device = BedrockDetector.device(player.uuid());
                joined.device(device.orElse(null));
                joined.accountType(accountType(player, device.isPresent()).name());
                players.recordJoin(joined);
                push(player);
            } catch (RuntimeException ex) {
                logger.error("Join record failed for " + player.name(), ex);
            }
        });
    }

    public void push(ProxyPlayer player) {
        PlayerData data = players.cached(player.uuid()).orElse(null);
        if (data == null || player.currentServer() == null || player.currentServer().isBlank()) return;
        // ~ Si lo expulsan nada más entrar (cuenta bloqueada) ya no hay servidor al que avisar.
        if (platform.findPlayerByUuid(player.uuid()).isEmpty()) return;

        player.sendToServer(
            new PlayerProfilePayload(
                data.takeNetworkJoin(),
                data.accountType(),
                data.device(),
                data.country(),
                data.joins(),
                data.joinNumber()
            ).encode()
        );
    }

    private static AccountType accountType(ProxyPlayer player, boolean bedrock) {
        if (bedrock) return AccountType.BEDROCK;
        return player.premium() ? AccountType.PREMIUM : AccountType.CRACKED;
    }
}
