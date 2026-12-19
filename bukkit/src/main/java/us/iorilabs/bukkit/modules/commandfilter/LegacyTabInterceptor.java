package us.iorilabs.bukkit.modules.commandfilter;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.util.NettyChannels;

// ~ Spigot 1.8 no tiene eventos para el TAB de comandos: las sugerencias solo se pueden filtrar en el paquete.
@RequiredArgsConstructor
final class LegacyTabInterceptor {

    private static final String HANDLER = "ioricore_tabfilter";
    private static final String REQUEST = "PacketPlayInTabComplete";
    private static final String RESPONSE = "PacketPlayOutTabComplete";

    private final CommandFilterService filter;

    static boolean needed() {
        try {
            Class.forName("org.bukkit.event.server.TabCompleteEvent");
            return false;
        } catch (ClassNotFoundException ex) {
            return true;
        }
    }

    void injectOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) inject(player);
    }

    void ejectOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) eject(player);
    }

    void inject(Player player) {
        Channel channel = NettyChannels.channel(player);
        if (channel == null) return;
        channel.eventLoop().execute(() -> {
            if (channel.pipeline().get(HANDLER) != null) return;
            if (channel.pipeline().get(NettyChannels.PACKET_HANDLER) == null) return;
            channel.pipeline().addBefore(NettyChannels.PACKET_HANDLER, HANDLER, new Filter(player));
        });
    }

    void eject(Player player) {
        Channel channel = NettyChannels.channel(player);
        if (channel == null) return;
        channel.eventLoop().execute(() -> {
            if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
        });
    }

    @RequiredArgsConstructor
    private final class Filter extends ChannelDuplexHandler {

        private final Player player;
        private volatile String buffer = "";

        @Override
        public void channelRead(ChannelHandlerContext context, Object packet) throws Exception {
            if (packet.getClass().getSimpleName().equals(REQUEST)) buffer = requested(packet);
            super.channelRead(context, packet);
        }

        @Override
        public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet.getClass().getSimpleName().equals(RESPONSE)) trim(packet);
            super.write(context, packet, promise);
        }

        private String requested(Object packet) {
            try {
                Field field = NettyChannels.fieldOfType(packet.getClass(), String.class);
                Object value = field == null ? null : field.get(packet);
                return value == null ? "" : value.toString();
            } catch (ReflectiveOperationException | RuntimeException ex) {
                return "";
            }
        }

        private void trim(Object packet) {
            String typed = buffer;
            if (!typed.startsWith("/")) return;
            try {
                Field field = NettyChannels.fieldOfType(packet.getClass(), String[].class);
                if (field == null) return;
                field.set(packet, allowed(typed, (String[]) field.get(packet)));
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }

        private String[] allowed(String typed, String[] completions) {
            if (typed.indexOf(' ') >= 0) return filter.hidden(player, typed) ? new String[0] : completions;

            List<String> kept = new ArrayList<>();
            for (String completion : completions) {
                if (!filter.hidden(player, completion)) kept.add(completion);
            }
            return kept.toArray(new String[0]);
        }
    }
}
