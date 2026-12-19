package us.iorilabs.bukkit.modules.core.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.chat.ChatControlService;
import us.iorilabs.proxy.commands.CommandSource;

public final class SlowChatCommand extends EssentialsCommand {

    private static final int MAX_SECONDS = 3600;

    private final ChatControlService chat;

    public SlowChatCommand(IoriCorePlugin plugin, ChatControlService chat) {
        super(plugin, "slowchat", Collections.singletonList("slow"), "ioricore.chat.slow");
        this.chat = chat;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.chat.slow")) return;
        if (args.length == 0) {
            sendUsage(source);
            return;
        }

        int seconds = "off".equalsIgnoreCase(args[0]) ? 0 : parse(args[0]);
        if (seconds < 0 || seconds > MAX_SECONDS) {
            send(source, "CHAT-CONTROL.SLOW-INVALID", Map.of("max", String.valueOf(MAX_SECONDS)));
            return;
        }

        chat.slowSeconds(seconds);
        String key = seconds == 0 ? "CHAT-CONTROL.SLOW-OFF" : "CHAT-CONTROL.SLOW-SET";
        Map<String, String> values = Map.of("player", source.name(), "seconds", String.valueOf(seconds));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(language.raw(online, key, values));
        }
        if (!source.isPlayer()) send(source, key, values);
    }

    private int parse(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return args.length <= 1 ? Arrays.asList("off", "3", "5", "10", "30") : Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "CHAT-CONTROL.SLOW-USAGE");
    }
}
