package us.iorilabs.bukkit.modules.core.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.menu.api.yaml.internal.ChatColorMenuInternals;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.modules.core.chat.ChatColorService;
import us.iorilabs.proxy.commands.CommandSource;

public final class ChatColorCommand extends EssentialsCommand {

    private static final String OFF = "off";

    private final ChatColorService colors;

    public ChatColorCommand(IoriCorePlugin plugin, ChatColorService colors) {
        super(plugin, "chatcolor", Arrays.asList("color", "colorchat"), ChatColorService.PERMISSION);
        this.colors = colors;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, ChatColorService.PERMISSION)) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        if (args.length == 0) {
            plugin.yamlMenus().open(player, ChatColorMenuInternals.MENU);
            return;
        }
        if (OFF.equalsIgnoreCase(args[0])) {
            colors.clear(player.getUniqueId());
            send(source, "ESSENTIALS.CHATCOLOR.CLEARED");
            return;
        }

        ChatColor color = ChatColorService.parse(args[0]);
        if (color == null) {
            send(source, "ESSENTIALS.CHATCOLOR.UNKNOWN", Map.of("color", args[0]));
            return;
        }
        String shown = ChatColorMenuInternals.shown(plugin, player, color);
        if (!colors.allowed(player, color)) {
            send(source, "ESSENTIALS.CHATCOLOR.LOCKED", Map.of("color", shown));
            return;
        }
        colors.set(player.getUniqueId(), color);
        send(source, "ESSENTIALS.CHATCOLOR.SET", Map.of("color", shown));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        Player player = EssentialsPlayers.player(source);
        if (player == null || args.length > 1) return Collections.emptyList();
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (ChatColor color : colors.available(player)) {
            String name = ChatColorService.label(color);
            if (name.startsWith(typed)) matches.add(name);
        }
        if (OFF.startsWith(typed)) matches.add(OFF);
        return matches;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.CHATCOLOR.USAGE");
    }
}
