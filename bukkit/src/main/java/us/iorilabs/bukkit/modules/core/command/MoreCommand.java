package us.iorilabs.bukkit.modules.core.command;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.proxy.commands.CommandSource;

public final class MoreCommand extends ItemCommand {

    public MoreCommand(IoriCorePlugin plugin) {
        super(plugin, "more", Collections.singletonList("stack"), "ioricore.essentials.more");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.more")) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        ItemStack hand = heldItem(source, player);
        if (hand == null) return;

        int amount = Math.max(hand.getMaxStackSize(), 1);
        hand.setAmount(amount);
        player.updateInventory();
        send(source, "ESSENTIALS.MORE.SUCCESS", Map.of("item", itemName(hand), "amount", String.valueOf(amount)));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.MORE.USAGE");
    }
}
