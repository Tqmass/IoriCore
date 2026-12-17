package us.iorilabs.bukkit.modules.commandfilter;

import java.util.Collection;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.EventExecutor;
import us.iorilabs.bukkit.IoriCorePlugin;

@UtilityClass
class ModernTabHook {

    private static final String COMMAND_SEND = "org.bukkit.event.player.PlayerCommandSendEvent";
    private static final String TAB_COMPLETE = "org.bukkit.event.server.TabCompleteEvent";

    static void register(IoriCorePlugin plugin, CommandFilterListener listener) {
        listen(plugin, listener, COMMAND_SEND, (ignored, event) ->
            listener.hide(get(event, "getPlayer"), ModernTabHook.<Collection<String>>get(event, "getCommands"))
        );
        listen(plugin, listener, TAB_COMPLETE, (ignored, event) -> {
            CommandSender sender = get(event, "getSender");
            List<String> completions = get(event, "getCompletions");
            set(event, listener.complete(sender, get(event, "getBuffer"), completions));
        });
    }

    private static void listen(IoriCorePlugin plugin, CommandFilterListener listener, String type, EventExecutor run) {
        try {
            Class<? extends Event> event = Class.forName(type).asSubclass(Event.class);
            EventExecutor guarded = (target, fired) -> {
                if (event.isInstance(fired)) run.execute(target, fired);
            };
            Bukkit.getPluginManager().registerEvent(event, listener, EventPriority.HIGHEST, guarded, plugin, true);
        } catch (ClassNotFoundException ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static <T> T get(Event event, String method) {
        try {
            return (T) event.getClass().getMethod(method).invoke(event);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(method, ex);
        }
    }

    private static void set(Event event, List<String> completions) {
        try {
            event.getClass().getMethod("setCompletions", List.class).invoke(event, completions);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("setCompletions", ex);
        }
    }
}
