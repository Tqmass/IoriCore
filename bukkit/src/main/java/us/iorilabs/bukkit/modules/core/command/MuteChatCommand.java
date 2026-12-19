package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.chat.ChatControlService;
import us.iorilabs.proxy.commands.CommandSource;

public final class MuteChatCommand extends EssentialsCommand {

    private final ChatControlService chat;

    public MuteChatCommand(IoriCorePlugin plugin, ChatControlService chat) {
        super(plugin, "mutechat", Collections.singletonList("chatmute"), "ioricore.chat.mute");
        this.chat = chat;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.chat.mute")) return;
        boolean muted = !chat.muted();
        chat.muted(muted);
        String key = muted ? "CHAT-CONTROL.MUTED-BROADCAST" : "CHAT-CONTROL.UNMUTED-BROADCAST";
        Map<String, String> who = Map.of("player", source.name());
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(language.raw(online, key, who));
        }
        if (!source.isPlayer()) send(source, key, who);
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
