package us.iorilabs.bukkit.modules.core.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.proxy.commands.CommandSource;

public final class LoreCommand extends ItemCommand {

    private static final int MAX_LINES = 30;
    private static final List<String> ACTIONS = Arrays.asList("add", "set", "remove", "clear");

    public LoreCommand(IoriCorePlugin plugin) {
        super(plugin, "lore", Collections.singletonList("itemlore"), "ioricore.essentials.lore");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, "ioricore.essentials.lore")) return;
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

        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        String action = args[0].toLowerCase(Locale.ROOT);
        String key;
        switch (action) {
            case "add":
                if (args.length < 2) {
                    sendUsage(source);
                    return;
                }
                if (lore.size() >= MAX_LINES) {
                    send(source, "ESSENTIALS.LORE.TOO-MANY", Map.of("max", String.valueOf(MAX_LINES)));
                    return;
                }
                lore.add(colored(text(args, 1)));
                key = "ESSENTIALS.LORE.ADDED";
                break;
            case "set":
                if (args.length < 3 || !validLine(args[1], lore)) {
                    send(source, "ESSENTIALS.LORE.INVALID-LINE", Map.of("lines", String.valueOf(lore.size())));
                    return;
                }
                lore.set(Integer.parseInt(args[1]) - 1, colored(text(args, 2)));
                key = "ESSENTIALS.LORE.CHANGED";
                break;
            case "remove":
                if (args.length < 2 || !validLine(args[1], lore)) {
                    send(source, "ESSENTIALS.LORE.INVALID-LINE", Map.of("lines", String.valueOf(lore.size())));
                    return;
                }
                lore.remove(Integer.parseInt(args[1]) - 1);
                key = "ESSENTIALS.LORE.REMOVED";
                break;
            case "clear":
                lore.clear();
                key = "ESSENTIALS.LORE.CLEARED";
                break;
            default:
                sendUsage(source);
                return;
        }

        meta.setLore(lore.isEmpty() ? null : lore);
        hand.setItemMeta(meta);
        send(source, key, Map.of("item", itemName(hand), "lines", String.valueOf(lore.size())));
    }

    private boolean validLine(String raw, List<String> lore) {
        try {
            int line = Integer.parseInt(raw);
            return line >= 1 && line <= lore.size();
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private String text(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1) return Collections.emptyList();
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String action : ACTIONS) {
            if (action.startsWith(typed)) matches.add(action);
        }
        return matches;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.LORE.USAGE");
    }
}
