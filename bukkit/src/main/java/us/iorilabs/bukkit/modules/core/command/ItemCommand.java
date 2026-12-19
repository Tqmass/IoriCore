package us.iorilabs.bukkit.modules.core.command;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.util.ColorUtil;
import us.iorilabs.proxy.commands.CommandSource;

// ~ Base de los comandos que editan el objeto que llevas en la mano (/rename, /lore, /enchant, /more).
abstract class ItemCommand extends EssentialsCommand {

    protected ItemCommand(IoriCorePlugin plugin, String name, List<String> aliases, String permission) {
        super(plugin, name, aliases, permission);
    }

    protected ItemStack heldItem(CommandSource source, Player player) {
        ItemStack hand = player.getInventory().getItemInHand();
        if (hand == null || hand.getType() == Material.AIR) {
            send(source, "ESSENTIALS.ITEM.EMPTY-HAND");
            return null;
        }
        return hand;
    }

    protected String colored(String text) {
        return ColorUtil.translate(text);
    }

    protected String itemName(ItemStack item) {
        return item.getType().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }
}
