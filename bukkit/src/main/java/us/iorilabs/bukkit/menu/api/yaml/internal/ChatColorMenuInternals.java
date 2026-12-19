package us.iorilabs.bukkit.menu.api.yaml.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.menu.api.yaml.YamlMenuService;
import us.iorilabs.bukkit.modules.core.CoreFeaturesModule;
import us.iorilabs.bukkit.modules.core.chat.ChatColorService;
import us.iorilabs.bukkit.util.ItemToken;

public final class ChatColorMenuInternals {

    public static final String MENU = "chat-color";

    private static final String MESSAGES = "ESSENTIALS.CHATCOLOR.";

    private ChatColorMenuInternals() {}

    public static void register(IoriCorePlugin plugin, YamlMenuService menus) {
        menus.dynamics().register("chatcolor.colors", (player, ctx) -> {
            ChatColorService service = service(plugin);
            if (service == null) return List.of();
            ChatColor current = service.current(player);
            List<Map<String, String>> out = new ArrayList<>();
            for (String[] entry : RanksMenuInternals.COLORS) {
                ChatColor color = ChatColorService.parse(entry[0]);
                ItemToken icon = ItemToken.parse(entry[2]);
                if (color == null || icon == null) continue;
                out.add(row(plugin, player, color, icon, color == current, service.allowed(player, color)));
            }
            return out;
        });

        menus.internals().registerEnricher(MENU, (player, menuId, ctx) -> {
            ChatColorService service = service(plugin);
            ChatColor current = service == null ? null : service.current(player);
            ctx.put(
                "current",
                current == null ? plugin.language().rawFor(player, MESSAGES + "NONE") : shown(plugin, player, current)
            );
        });

        menus.internals().register("chatcolor.select", (player, argument, ctx, menu) -> {
            ChatColorService service = service(plugin);
            ChatColor color = service == null ? null : ChatColorService.parse(argument);
            if (color == null) return;
            Map<String, String> placeholders = Map.of("color", shown(plugin, player, color));
            if (!service.allowed(player, color)) {
                plugin.sounds().play(player, "DENY");
                player.sendMessage(plugin.language().rawFor(player, MESSAGES + "LOCKED", placeholders));
                return;
            }
            service.set(player.getUniqueId(), color);
            plugin.sounds().play(player, "SUCCESS");
            player.sendMessage(plugin.language().rawFor(player, MESSAGES + "SET", placeholders));
            menu.refresh(player);
        });

        menus.internals().register("chatcolor.clear", (player, argument, ctx, menu) -> {
            ChatColorService service = service(plugin);
            if (service == null) return;
            service.clear(player.getUniqueId());
            player.sendMessage(plugin.language().rawFor(player, MESSAGES + "CLEARED"));
            menu.refresh(player);
        });
    }

    public static String shown(IoriCorePlugin plugin, Player player, ChatColor color) {
        return color + plugin.language().rawFor(player, "RANKS.MENU.COLORS." + color.name());
    }

    private static Map<String, String> row(
        IoriCorePlugin plugin,
        Player player,
        ChatColor color,
        ItemToken icon,
        boolean active,
        boolean allowed
    ) {
        String state = active ? "SELECTED" : allowed ? "CLICK" : "LOCKED";
        Map<String, String> row = new HashMap<>();
        row.put("color-key", color.name());
        row.put("color-code", color.toString());
        row.put("color-name", plugin.language().rawFor(player, "RANKS.MENU.COLORS." + color.name()));
        row.put("display", plugin.language().rawFor(player, MESSAGES + "MENU.NAME-" + state, row));
        row.put("status", plugin.language().rawFor(player, MESSAGES + "MENU.STATUS-" + state));
        row.put("action", plugin.language().rawFor(player, MESSAGES + "MENU.ACTION-" + state));
        row.put("material", icon.material().name());
        row.put("material-fallback", icon.material().name());
        row.put("item-data", String.valueOf(icon.data()));
        row.put("glow", String.valueOf(active));
        return row;
    }

    private static ChatColorService service(IoriCorePlugin plugin) {
        if (plugin.modules() == null) return null;
        CoreFeaturesModule core = plugin.modules().get(ModuleId.CORE);
        return core == null ? null : core.chatColors();
    }
}
