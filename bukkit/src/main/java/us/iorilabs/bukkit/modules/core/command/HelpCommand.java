package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.proxy.commands.CommandSource;

public final class HelpCommand extends EssentialsCommand {

    public HelpCommand(IoriCorePlugin plugin) {
        super(plugin, "help", List.of("ayuda"), "ioricore.help");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.help")) return;
        sendUsage(source);
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.HELP");
    }
}
