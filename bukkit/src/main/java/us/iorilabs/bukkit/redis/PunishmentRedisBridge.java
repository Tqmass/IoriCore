package us.iorilabs.bukkit.redis;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import us.iorilabs.api.punishment.PunishmentType;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.api.redis.NetworkEventType;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.punishment.Punishment;
import us.iorilabs.bukkit.punishment.PunishmentNotice;
import us.iorilabs.bukkit.punishment.PunishmentService;
import us.iorilabs.bukkit.punishment.PunishmentsModule;

@RequiredArgsConstructor
public final class PunishmentRedisBridge {

    private final IoriCorePlugin plugin;
    private final CoreRedisService redis;

    public void register() {
        redis.subscribe(NetworkEventType.PUNISHMENT_APPLIED, this::onRemote);
        redis.subscribe(NetworkEventType.PUNISHMENT_INVALIDATE, this::onRemote);
    }

    public void applied(Punishment punishment) {
        if (!addressed(punishment)) return;
        redis.publish(NetworkEventType.PUNISHMENT_APPLIED, describe(punishment, punishment.actorName()));
    }

    public void revoked(Punishment punishment) {
        if (!addressed(punishment)) return;

        JsonObject data = describe(punishment, punishment.revokedBy());
        data.addProperty(NetworkEventKeys.UUID, data.get(NetworkEventKeys.TARGET_UUID).getAsString());
        redis.publish(NetworkEventType.PUNISHMENT_INVALIDATE, data);
    }

    private static boolean addressed(Punishment punishment) {
        return punishment != null && (punishment.targetId() != null || punishment.targetIp() != null);
    }

    private static JsonObject describe(Punishment punishment, String actor) {
        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.TYPE, punishment.type().name());
        data.addProperty(
            NetworkEventKeys.TARGET_UUID,
            punishment.targetId() == null ? "" : punishment.targetId().toString()
        );
        if (punishment.targetIp() != null) data.addProperty(NetworkEventKeys.TARGET_IP, punishment.targetIp());
        data.addProperty(NetworkEventKeys.TARGET_NAME, punishment.targetName() == null ? "" : punishment.targetName());
        data.addProperty(NetworkEventKeys.ACTOR, actor == null ? "" : actor);
        data.addProperty(NetworkEventKeys.REASON, punishment.reason() == null ? "" : punishment.reason());
        data.addProperty(NetworkEventKeys.EXPIRES_AT, punishment.expiresAt());
        data.addProperty(NetworkEventKeys.SILENT, punishment.silent());
        data.addProperty(NetworkEventKeys.ID, punishment.id());
        return data;
    }

    public void invalidated(UUID targetId, PunishmentType type) {
        if (targetId == null) return;

        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.UUID, targetId.toString());
        if (type != null) data.addProperty(NetworkEventKeys.TYPE, type.name());
        redis.publish(NetworkEventType.PUNISHMENT_INVALIDATE, data);
    }

    private void onRemote(CoreRedisEvent event) {
        UUID target = event.uuid(NetworkEventKeys.TARGET_UUID);
        if (target == null) target = event.uuid(NetworkEventKeys.UUID);
        if (target == null && !event.data().has(NetworkEventKeys.TARGET_IP)) return;

        PunishmentService service = service();
        if (service == null) return;

        Punishment punishment = read(event, target);
        if (punishment != null && event.data().has(NetworkEventKeys.PERSIST)) {
            if (event.data().get(NetworkEventKeys.PERSIST).getAsBoolean()) {
                service.punishFromNetwork(
                    punishment.type(),
                    target,
                    punishment.targetName(),
                    punishment.actorName(),
                    punishment.reason(),
                    punishment.expiresAt(),
                    event.eventId()
                );
            }
        }

        service.invalidateBanCache(target);
        service.invalidateMuteCache(target);
        UUID refresh = target;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (punishment != null) announce(event, punishment);
            if (refresh == null || Bukkit.getPlayer(refresh) == null) return;
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> service.refreshMute(refresh));
        });
    }

    private void announce(CoreRedisEvent event, Punishment punishment) {
        if (event.networkType() == NetworkEventType.PUNISHMENT_APPLIED) {
            PunishmentNotice.deliver(plugin.language(), punishment);
        } else if (punishment.type() == PunishmentType.MUTE || punishment.type() == PunishmentType.TEMPMUTE) {
            PunishmentNotice.unmuted(plugin.language(), punishment);
        }
    }

    private static Punishment read(CoreRedisEvent event, UUID target) {
        JsonObject data = event.data();
        if (data == null || !data.has(NetworkEventKeys.TYPE)) return null;

        try {
            Punishment punishment = new Punishment();
            punishment
                .type(PunishmentType.valueOf(text(data, NetworkEventKeys.TYPE).trim().toUpperCase(Locale.ROOT)))
                .targetId(target)
                .targetName(text(data, NetworkEventKeys.TARGET_NAME))
                .targetIp(data.has(NetworkEventKeys.TARGET_IP) ? text(data, NetworkEventKeys.TARGET_IP) : null)
                .actorName(text(data, NetworkEventKeys.ACTOR))
                .reason(text(data, NetworkEventKeys.REASON))
                .expiresAt(
                    data.has(NetworkEventKeys.EXPIRES_AT) ? data.get(NetworkEventKeys.EXPIRES_AT).getAsLong() : 0L
                )
                .silent(data.has(NetworkEventKeys.SILENT) && data.get(NetworkEventKeys.SILENT).getAsBoolean());
            punishment.id(data.has(NetworkEventKeys.ID) ? data.get(NetworkEventKeys.ID).getAsLong() : 0L);
            return punishment;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String text(JsonObject data, String key) {
        return data.has(key) && !data.get(key).isJsonNull() ? data.get(key).getAsString() : "";
    }

    private PunishmentService service() {
        if (plugin.modules() == null) return null;
        for (CoreModule module : plugin.modules().all()) {
            if (module instanceof PunishmentsModule punishments) return punishments.punishments();
        }
        return null;
    }
}
