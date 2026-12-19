package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.feed.AutoFeedListener;
import us.iorilabs.proxy.commands.CommandSource;

public final class AutoFeedCommand extends EssentialsCommand {

    private final AutoFeedListener feed;

    public AutoFeedCommand(IoriCorePlugin plugin, AutoFeedListener feed) {
        super(plugin, "autofeed", Collections.singletonList("af"), AutoFeedListener.PERMISSION);
        this.feed = feed;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, AutoFeedListener.PERMISSION)) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        send(source, feed.toggle(player) ? "ESSENTIALS.AUTOFEED.ENABLED" : "ESSENTIALS.AUTOFEED.DISABLED");
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.AUTOFEED.USAGE");
    }
}
