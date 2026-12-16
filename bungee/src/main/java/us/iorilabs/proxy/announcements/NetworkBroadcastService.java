package us.iorilabs.proxy.announcements;

import com.google.gson.JsonObject;
import java.util.Map;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.utilities.ColorUtil;

public final class NetworkBroadcastService {

    private final ProxyPlatform platform;
    private final RedisService redis;
    private final LanguageManager language;
    private final String proxyId;

    public NetworkBroadcastService(
        ProxyPlatform platform,
        RedisService redis,
        LanguageManager language,
        String proxyId
    ) {
        this.platform = platform;
        this.redis = redis;
        this.language = language;
        this.proxyId = proxyId;
        redis.subscribe(ProxyEventType.NETWORK_BROADCAST.id(), this::onRemote);
    }

    public void announce(String message) {
        if (message == null || message.isBlank()) return;
        show(message);

        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.MESSAGE, message);
        redis.publish(new RedisEvent(ProxyEventType.NETWORK_BROADCAST.id(), proxyId, data));
    }

    private void onRemote(RedisEvent event) {
        if (proxyId.equals(event.originProxyId()) || !event.data().has(NetworkEventKeys.MESSAGE)) return;
        show(event.data().get(NetworkEventKeys.MESSAGE).getAsString());
    }

    private void show(String message) {
        Map<String, String> placeholders = Map.of("message", ColorUtil.escapeTags(message));
        for (String line : language.rawList("announce.network", placeholders)) {
            platform.broadcast(line);
        }
    }
}
