package us.iorilabs.bukkit.modules.core.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.modules.core.vanish.VanishService;
import us.iorilabs.proxy.commands.CommandSource;

public final class ListCommand extends EssentialsCommand {

    private static final String SEE_VANISHED = "ioricore.essentials.vanish.see";

    private final VanishService vanish;

    public ListCommand(IoriCorePlugin plugin, VanishService vanish) {
        super(plugin, "list", Arrays.asList("who", "online"), "ioricore.essentials.list");
        this.vanish = vanish;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.list")) return;
        Player viewer = EssentialsPlayers.player(source);
        boolean seesAll =
            viewer == null || source.hasPermission(SEE_VANISHED) || source.hasPermission("ioricore.admin");

        List<String> names = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            boolean hidden = vanish.vanished(online.getUniqueId());
            if (hidden && !seesAll) continue;
            String name = online.getDisplayName();
            names.add(hidden ? language.raw(source, "ESSENTIALS.LIST.VANISHED", Map.of("player", name)) : name);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);

        String separator = language.raw(source, "ESSENTIALS.LIST.SEPARATOR");
        Map<String, String> values = Map.of(
            "online",
            String.valueOf(names.size()),
            "max",
            String.valueOf(Bukkit.getMaxPlayers()),
            "players",
            names.isEmpty() ? language.raw(source, "ESSENTIALS.LIST.NOBODY") : String.join(separator, names)
        );
        for (String line : language.list(source, "ESSENTIALS.LIST.FORMAT", values)) {
            source.sendMessage(line);
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.LIST.USAGE");
    }
}
