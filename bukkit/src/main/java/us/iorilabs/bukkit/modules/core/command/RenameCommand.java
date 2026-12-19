package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.proxy.commands.CommandSource;

public final class RenameCommand extends ItemCommand {

    private static final int MAX_LENGTH = 64;

    public RenameCommand(IoriCorePlugin plugin) {
        super(plugin, "rename", Collections.singletonList("itemname"), "ioricore.essentials.rename");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.rename")) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        if (args.length == 0) {
            sendUsage(source);
            return;
        }
        ItemStack hand = heldItem(source, player);
        if (hand == null) return;

        ItemMeta meta = hand.getItemMeta();
        if (meta == null) {
            send(source, "ESSENTIALS.ITEM.EMPTY-HAND");
            return;
        }

        if (args.length == 1 && "off".equalsIgnoreCase(args[0])) {
            meta.setDisplayName(null);
            hand.setItemMeta(meta);
            send(source, "ESSENTIALS.RENAME.RESET", Map.of("item", itemName(hand)));
            return;
        }

        String name = String.join(" ", args);
        if (name.length() > MAX_LENGTH) {
            send(source, "ESSENTIALS.RENAME.TOO-LONG", Map.of("max", String.valueOf(MAX_LENGTH)));
            return;
        }
        meta.setDisplayName(colored(name));
        hand.setItemMeta(meta);
        send(source, "ESSENTIALS.RENAME.SUCCESS", Map.of("item", itemName(hand), "name", colored(name)));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.RENAME.USAGE");
    }
}
