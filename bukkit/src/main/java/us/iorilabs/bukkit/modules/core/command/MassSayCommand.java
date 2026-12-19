package us.iorilabs.bukkit.modules.core.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.chatformat.ChatText;
import us.iorilabs.proxy.commands.CommandSource;

public final class MassSayCommand extends EssentialsCommand {

    private static final String EXEMPT = "ioricore.essentials.sudo.exempt";

    public MassSayCommand(IoriCorePlugin plugin) {
        super(plugin, "masssay", Collections.singletonList("forceall"), "ioricore.essentials.masssay");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.masssay")) return;
        String message = String.join(" ", args).trim();
        if (message.isEmpty()) {
            sendUsage(source);
            return;
        }
        // ~ player.chat("/algo") ejecuta el comando: eso sería un sudo masivo y tiene su propio permiso.
        if (message.startsWith("/")) {
            send(source, "ESSENTIALS.MASSSAY.NO-COMMANDS");
            return;
        }

        int count = 0;
        for (Player online : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            if (online.hasPermission(EXEMPT)) continue;
            online.chat(message);
            count++;
        }
        plugin.getLogger().info("MassSay · " + source.name() + " -> " + count + " players: " + message);
        if (count == 0) {
            send(source, "ESSENTIALS.MASSSAY.NOBODY");
            return;
        }

        String line = language.raw(
            source,
            "ESSENTIALS.MASSSAY.SUCCESS",
            Map.of("count", String.valueOf(count), "message", ChatText.SLOT)
        );
        source.sendMessage(ChatText.inject(line, message));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.MASSSAY.USAGE");
    }
}
