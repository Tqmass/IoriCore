package us.iorilabs.bukkit.modules.core.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.chat.SocialSpyService;
import us.iorilabs.proxy.commands.CommandSource;

public final class SocialSpyCommand extends EssentialsCommand {

    private final SocialSpyService spy;

    public SocialSpyCommand(IoriCorePlugin plugin, SocialSpyService spy) {
        super(plugin, "socialspy", Arrays.asList("spy", "sspy"), SocialSpyService.PERMISSION);
        this.spy = spy;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, SocialSpyService.PERMISSION)) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        send(
            source,
            spy.toggle(player.getUniqueId()) ? "ESSENTIALS.SOCIALSPY.ENABLED" : "ESSENTIALS.SOCIALSPY.DISABLED"
        );
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.SOCIALSPY.USAGE");
    }
}
