package us.iorilabs.bukkit.util;

import io.netty.channel.Channel;
import java.lang.reflect.Field;
import lombok.experimental.UtilityClass;
import org.bukkit.entity.Player;

@UtilityClass
public class NettyChannels {

    public static final String PACKET_HANDLER = "packet_handler";

    public static Channel channel(Player player) {
        try {
            Object connection = member(handle(player), "PlayerConnection");
            Object network = member(connection, "NetworkManager");
            if (network == null) return null;
            Field field = fieldOfType(network.getClass(), Channel.class);
            return field == null ? null : (Channel) field.get(network);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    public static Object handle(Player player) {
        try {
            return player.getClass().getMethod("getHandle").invoke(player);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    public static Object member(Object owner, String typeName) throws IllegalAccessException {
        if (owner == null) return null;
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!field.getType().getSimpleName().equals(typeName)) continue;
                field.setAccessible(true);
                return field.get(owner);
            }
        }
        return null;
    }

    public static Field fieldOfType(Class<?> owner, Class<?> wanted) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!wanted.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    return field;
                } catch (RuntimeException ignored) {}
            }
        }
        return null;
    }
}
