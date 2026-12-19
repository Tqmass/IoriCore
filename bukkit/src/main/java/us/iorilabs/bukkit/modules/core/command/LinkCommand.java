package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.util.ClickableLine;
import us.iorilabs.proxy.commands.CommandSource;

// ~ Un comando por cada entrada de LINKS en settings.yml (/discord, /store…). El texto sale de messages/ (LINKS.<CLAVE>).
public final class LinkCommand extends EssentialsCommand {

    private final String key;
    private final String url;

    public LinkCommand(IoriCorePlugin plugin, String key, List<String> aliases, String url) {
        super(plugin, key.toLowerCase(Locale.ROOT), aliases, "");
        this.key = key.toUpperCase(Locale.ROOT);
        this.url = url;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        Map<String, String> values = Map.of("url", display(), "name", name());
        List<String> lines = language.list(source, "LINKS." + key, values);
        if (lines.isEmpty()) lines = language.list(source, "LINKS.DEFAULT", values);

        Player player = EssentialsPlayers.player(source);
        String hover = language.raw(source, "LINKS.HOVER", values);
        for (String line : lines) {
            if (player == null || line.trim().isEmpty()) source.sendMessage(line);
            else ClickableLine.sendUrl(player, line, url, hover);
        }
    }

    private String display() {
        return url.replaceFirst("^https?://", "");
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {}
}
