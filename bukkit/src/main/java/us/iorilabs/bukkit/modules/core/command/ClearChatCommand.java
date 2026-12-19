package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.chat.ChatControlService;
import us.iorilabs.proxy.commands.CommandSource;

public final class ClearChatCommand extends EssentialsCommand {

    private static final int BLANK_LINES = 100;

    private final ChatControlService chat;

    public ClearChatCommand(IoriCorePlugin plugin, ChatControlService chat) {
        super(plugin, "clearchat", Collections.singletonList("cc"), "ioricore.chat.clear");
        this.chat = chat;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.chat.clear")) return;
        Map<String, String> who = Map.of("player", source.name());
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!chat.bypasses(online)) {
                for (int i = 0; i < BLANK_LINES; i++) online.sendMessage(" ");
            }
            online.sendMessage(language.raw(online, "CHAT-CONTROL.CLEARED", who));
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "CHAT-CONTROL.USAGE");
    }
}
