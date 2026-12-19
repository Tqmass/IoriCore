package us.iorilabs.bukkit.modules.disguise;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// ~ Servidores 1.8 – 1.19.2: cambia el perfil (nombre y skin) dentro del paquete de la lista de jugadores
// ~ justo antes de salir hacia cada cliente. El perfil real del servidor no se toca.
final class ProfilePacketRewriter {

    private static final String HANDLER = "ioricore_disguise";
    private static final String ANCHOR = "packet_handler";
    private static final String TEXTURES = "textures";
    private static final int ADD_PLAYER = 0;
    private static final int REMOVE_PLAYER = 4;

    private final Class<?> infoPacket;
    private final Field entries;
    private final Constructor<?> constructor;
    private volatile Field profileField;

    private ProfilePacketRewriter(Class<?> infoPacket, Field entries, Constructor<?> constructor) {
        this.infoPacket = infoPacket;
        this.entries = entries;
        this.constructor = constructor;
    }

    static ProfilePacketRewriter create() {
        Class<?> packet = packetClass();
        if (packet == null) return null;
        Field list = fieldOfType(packet, List.class);
        Constructor<?> found = null;
        for (Constructor<?> candidate : packet.getConstructors()) {
            Class<?>[] types = candidate.getParameterTypes();
            if (types.length == 2 && types[0].isEnum() && types[1].isArray()) found = candidate;
        }
        return list == null || found == null ? null : new ProfilePacketRewriter(packet, list, found);
    }

    private static Class<?> packetClass() {
        String craft = Bukkit.getServer().getClass().getPackage().getName();
        String revision = craft.substring(craft.lastIndexOf('.') + 1);
        for (String name : new String[] {
            "net.minecraft.server." + revision + ".PacketPlayOutPlayerInfo",
            "net.minecraft.network.protocol.game.PacketPlayOutPlayerInfo",
        }) {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException | LinkageError ignored) {}
        }
        return null;
    }

    void inject(Player player) {
        Channel channel = channel(player);
        if (channel == null) return;
        try {
            if (channel.pipeline().get(HANDLER) == null && channel.pipeline().get(ANCHOR) != null) {
                channel.pipeline().addBefore(ANCHOR, HANDLER, new Rewriter());
            }
        } catch (RuntimeException ignored) {}
    }

    void eject(Player player) {
        Channel channel = channel(player);
        if (channel == null) return;
        try {
            if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
        } catch (RuntimeException ignored) {}
    }

    // ~ Reenvía a un jugador su propia entrada de la lista, para que vea su nombre y cara nuevos.
    void resend(Player player) {
        Channel channel = channel(player);
        Object handle = handle(player);
        if (channel == null || handle == null) return;
        try {
            Class<?>[] types = constructor.getParameterTypes();
            Object[] actions = types[0].getEnumConstants();
            Object players = Array.newInstance(types[1].getComponentType(), 1);
            Array.set(players, 0, handle);
            channel.write(constructor.newInstance(actions[REMOVE_PLAYER], players));
            channel.writeAndFlush(constructor.newInstance(actions[ADD_PLAYER], players));
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
    }

    private void rewrite(Object packet) {
        try {
            Object raw = entries.get(packet);
            if (!(raw instanceof List)) return;
            for (Object entry : (List<?>) raw) {
                if (entry == null) continue;
                Field field = profileField(entry.getClass());
                if (field == null) return;
                GameProfile real = (GameProfile) field.get(entry);
                Disguise disguise = real == null ? null : Disguises.of(real.getId());
                if (disguise == null || disguise.name().equals(real.getName())) continue;
                field.set(entry, fake(real, disguise));
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
    }

    private GameProfile fake(GameProfile real, Disguise disguise) {
        GameProfile profile = new GameProfile(real.getId(), disguise.name());
        Skin skin = disguise.skin();
        if (skin == null || !skin.valid()) {
            profile.getProperties().putAll(real.getProperties());
            return profile;
        }
        String signature = skin.signature();
        profile
            .getProperties()
            .put(
                TEXTURES,
                signature == null || signature.isEmpty()
                    ? new Property(TEXTURES, skin.value())
                    : new Property(TEXTURES, skin.value(), signature)
            );
        return profile;
    }

    private Field profileField(Class<?> entryType) {
        Field field = profileField;
        if (field != null) return field;
        field = fieldOfType(entryType, GameProfile.class);
        profileField = field;
        return field;
    }

    private Channel channel(Player player) {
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

    private Object handle(Player player) {
        try {
            return player.getClass().getMethod("getHandle").invoke(player);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static Object member(Object owner, String typeName) throws IllegalAccessException {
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

    private static Field fieldOfType(Class<?> owner, Class<?> wanted) {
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

    private final class Rewriter extends ChannelOutboundHandlerAdapter {

        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
            if (Disguises.any() && infoPacket.isInstance(message)) rewrite(message);
            super.write(context, message, promise);
        }
    }
}
