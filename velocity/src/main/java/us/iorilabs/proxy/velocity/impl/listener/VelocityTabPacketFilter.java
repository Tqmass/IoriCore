package us.iorilabs.proxy.velocity.impl.listener;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.proxy.Player;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.velocity.command.VelocityCommandSource;

// ~ Velocity no lanza TabCompleteEvent cuando el texto empieza por "/": en 1.8-1.12 la lista de comandos
// ~ llega entera al cliente. Aquí se filtra el paquete de respuesta antes de enviarlo.
@RequiredArgsConstructor
public final class VelocityTabPacketFilter {

    private static final String HANDLER = "ioricore-tab-filter";
    private static final String NEXT_HANDLER = "handler";

    private final IoriProxy core;
    private boolean failed;

    @Subscribe
    public void onLogin(PostLoginEvent event) {
        Player player = event.getPlayer();
        try {
            Object connection = call(player, "getConnection");
            Channel channel = (Channel) call(connection, "getChannel");
            if (channel.pipeline().get(HANDLER) == null) {
                channel.pipeline().addBefore(NEXT_HANDLER, HANDLER, new Tap(player));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn(ex);
        }
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private void warn(Throwable ex) {
        if (failed) return;
        failed = true;
        core.logger().warn("Tab filter for 1.8-1.12 clients is not available on this Velocity build: " + ex);
    }

    @RequiredArgsConstructor
    private final class Tap extends ChannelDuplexHandler {

        private final Player player;
        private String typed = "";

        @Override
        public void channelRead(ChannelHandlerContext context, Object packet) throws Exception {
            if (packet.getClass().getSimpleName().equals("TabCompleteRequestPacket")) {
                typed = String.valueOf(call(packet, "getCommand"));
            }
            super.channelRead(context, packet);
        }

        @Override
        public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet.getClass().getSimpleName().equals("TabCompleteResponsePacket")) filter(packet);
            super.write(context, packet, promise);
        }

        private void filter(Object packet) {
            if (
                core.tabCompleteFilter() == null ||
                core.commandBlocker() == null ||
                !core.configs().settings().moduleEnabled("command_whitelist")
            ) return;
            try {
                List<?> offers = (List<?>) call(packet, "getOffers");
                List<String> texts = new ArrayList<>(offers.size());
                for (Object offer : offers) texts.add((String) call(offer, "getText"));
                Set<String> visible = new HashSet<>(
                    core.tabCompleteFilter().filter(new VelocityCommandSource(player), typed, texts)
                );
                Set<String> seen = new HashSet<>();
                int[] index = { 0 };
                offers.removeIf(offer -> {
                    String text = texts.get(index[0]++);
                    return !visible.contains(text) || !seen.add(text);
                });
            } catch (ReflectiveOperationException | RuntimeException ex) {
                warn(ex);
            }
        }
    }
}
