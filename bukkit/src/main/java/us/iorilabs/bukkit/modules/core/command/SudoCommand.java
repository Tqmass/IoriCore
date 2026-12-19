package us.iorilabs.bukkit.modules.core.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.proxy.commands.CommandSource;

public final class SudoCommand extends EssentialsCommand {

    private static final String EXEMPT = "ioricore.essentials.sudo.exempt";
    private static final String CHAT_PREFIX = "c:";

    public SudoCommand(IoriCorePlugin plugin) {
        super(plugin, "sudo", Collections.singletonList("forcecmd"), "ioricore.essentials.sudo");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.sudo")) return;
        if (args.length < 2) {
            sendUsage(source);
            return;
        }

        Player target = EssentialsPlayers.findOnline(source, args[0]);
        if (target == null) {
            send(source, "ESSENTIALS.PLAYER-NOT-FOUND", Map.of("player", args[0]));
            return;
        }
        if (source.isPlayer() && target.hasPermission(EXEMPT)) {
            send(source, "ESSENTIALS.SUDO.EXEMPT", Map.of("player", target.getName()));
            return;
        }

        String input = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        boolean chat = input.regionMatches(true, 0, CHAT_PREFIX, 0, CHAT_PREFIX.length());
        String action = chat ? input.substring(CHAT_PREFIX.length()).trim() : stripSlash(input);
        if (action.isEmpty()) {
            sendUsage(source);
            return;
        }

        if (chat) target.chat(action);
        else target.performCommand(action);
        plugin.getLogger().info("Sudo · " + source.name() + " -> " + target.getName() + ": " + input);
        send(
            source,
            chat ? "ESSENTIALS.SUDO.CHAT" : "ESSENTIALS.SUDO.COMMAND",
            Map.of("player", target.getName(), "action", action)
        );
    }

    private String stripSlash(String input) {
        return input.startsWith("/") ? input.substring(1) : input;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.SUDO.USAGE");
    }
}
