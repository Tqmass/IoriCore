package us.iorilabs.bukkit.modules.core.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.proxy.commands.CommandSource;

public final class EnchantCommand extends ItemCommand {

    private static final int MAX_LEVEL = 1000;

    public EnchantCommand(IoriCorePlugin plugin) {
        super(plugin, "enchant", Collections.singletonList("enchantment"), "ioricore.essentials.enchant");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.enchant")) return;
        Player player = requirePlayer(source);
        if (player == null) return;
        if (args.length < 2) {
            sendUsage(source);
            return;
        }
        ItemStack hand = heldItem(source, player);
        if (hand == null) return;

        Enchantment enchantment = Enchantment.getByName(args[0].toUpperCase(Locale.ROOT));
        if (enchantment == null) {
            send(source, "ESSENTIALS.ENCHANT.UNKNOWN", Map.of("enchant", args[0]));
            return;
        }
        int level = level(args[1]);
        if (level < 0 || level > MAX_LEVEL) {
            send(source, "ESSENTIALS.ENCHANT.INVALID-LEVEL", Map.of("max", String.valueOf(MAX_LEVEL)));
            return;
        }

        Map<String, String> values = Map.of(
            "enchant",
            enchantment.getName().toLowerCase(Locale.ROOT),
            "level",
            String.valueOf(level),
            "item",
            itemName(hand)
        );
        if (level == 0) {
            hand.removeEnchantment(enchantment);
            send(source, "ESSENTIALS.ENCHANT.REMOVED", values);
            return;
        }
        hand.addUnsafeEnchantment(enchantment, level);
        send(source, "ESSENTIALS.ENCHANT.SUCCESS", values);
    }

    private int level(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1) return Collections.emptyList();
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (Enchantment enchantment : Enchantment.values()) {
            if (enchantment == null || enchantment.getName() == null) continue;
            String name = enchantment.getName().toLowerCase(Locale.ROOT);
            if (name.startsWith(typed)) matches.add(name);
        }
        return matches;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.ENCHANT.USAGE");
    }
}
