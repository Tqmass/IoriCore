package us.iorilabs.bukkit.menu.api.yaml.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.menu.api.yaml.YamlMenuService;
import us.iorilabs.bukkit.modules.disguise.Disguise;
import us.iorilabs.bukkit.modules.disguise.DisguiseModule;
import us.iorilabs.bukkit.modules.disguise.DisguiseService;
import us.iorilabs.bukkit.modules.disguise.DisguiseType;
import us.iorilabs.bukkit.modules.disguise.Disguises;

public final class DisguiseMenuInternals {

    private DisguiseMenuInternals() {}

    public static void register(IoriCorePlugin plugin, YamlMenuService menus) {
        menus.dynamics().register("disguise.types", (player, ctx) -> {
            DisguiseService service = service(plugin);
            if (service == null) return List.of();
            Disguise current = Disguises.of(player.getUniqueId());
            List<Map<String, String>> out = new ArrayList<>();
            for (DisguiseType type : service.types()) out.add(row(plugin, player, type, current));
            return out;
        });

        menus.internals().registerEnricher("disguise", (player, menuId, ctx) -> {
            Disguise current = Disguises.of(player.getUniqueId());
            ctx.put(
                "current",
                current == null ? plugin.language().rawFor(player, "DISGUISE.MENU.NONE") : current.name()
            );
        });

        menus.internals().register("disguise.select", (player, argument, ctx, menu) -> {
            DisguiseService service = service(plugin);
            DisguiseType type = service == null ? null : service.type(argument);
            if (type == null) return;
            if (!type.usableBy(player)) {
                plugin.sounds().play(player, "DENY");
                player.sendMessage(plugin.language().rawFor(player, "DISGUISE.LOCKED"));
                return;
            }
            String problem = service.problem(player, type.name());
            if (problem != null) {
                plugin.sounds().play(player, "DENY");
                player.sendMessage(plugin.language().rawFor(player, problem, Map.of("name", type.name())));
                return;
            }
            player.closeInventory();
            plugin.sounds().play(player, "SUCCESS");
            service.disguise(player, type.name(), type.skinOwner(), type.fixedSkin());
        });

        menus.internals().register("disguise.clear", (player, argument, ctx, menu) -> {
            DisguiseService service = service(plugin);
            if (service == null) return;
            boolean removed = service.undisguise(player);
            player.sendMessage(
                plugin.language().rawFor(player, removed ? "DISGUISE.REMOVED" : "DISGUISE.NOT-DISGUISED")
            );
            menu.refresh(player);
        });
    }

    private static Map<String, String> row(IoriCorePlugin plugin, Player player, DisguiseType type, Disguise current) {
        boolean active = current != null && current.name().equalsIgnoreCase(type.name());
        String state = active ? "SELECTED" : type.usableBy(player) ? "CLICK" : "LOCKED";
        Map<String, String> name = Map.of("name", type.name());
        Map<String, String> row = new HashMap<>();
        row.put("id", type.id());
        row.put("name", type.name());
        row.put("skin", type.skinOwner());
        row.put("display", plugin.language().rawFor(player, "DISGUISE.MENU.NAME-" + state, name));
        row.put("status", plugin.language().rawFor(player, "DISGUISE.MENU.STATUS-" + state));
        row.put("action", plugin.language().rawFor(player, "DISGUISE.MENU.ACTION-" + state));
        row.put("glow", String.valueOf(active));
        return row;
    }

    private static DisguiseService service(IoriCorePlugin plugin) {
        if (plugin.modules() == null) return null;
        DisguiseModule module = plugin.modules().get(ModuleId.DISGUISE);
        return module == null ? null : module.service();
    }
}
