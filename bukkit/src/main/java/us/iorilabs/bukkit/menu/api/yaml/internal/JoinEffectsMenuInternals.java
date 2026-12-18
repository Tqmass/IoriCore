package us.iorilabs.bukkit.menu.api.yaml.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.menu.api.yaml.YamlMenuService;
import us.iorilabs.bukkit.modules.joineffects.JoinCosmetic;
import us.iorilabs.bukkit.modules.joineffects.JoinEffectsModule;
import us.iorilabs.bukkit.modules.joineffects.JoinEffectsService;

public final class JoinEffectsMenuInternals {

    private JoinEffectsMenuInternals() {}

    public static void register(IoriCorePlugin plugin, YamlMenuService menus) {
        menus.dynamics().register("joineffects.all", (player, ctx) -> {
            JoinEffectsService effects = effects(plugin);
            if (effects == null) return List.of();
            JoinCosmetic selected = effects.selected(player);
            List<Map<String, String>> out = new ArrayList<>();
            for (JoinCosmetic cosmetic : effects.cosmetics()) out.add(row(plugin, player, cosmetic, selected));
            return out;
        });

        menus.internals().registerEnricher("join-effects", (player, menuId, ctx) -> {
            JoinEffectsService effects = effects(plugin);
            JoinCosmetic selected = effects == null ? null : effects.selected(player);
            ctx.put(
                "current",
                selected == null ? plugin.language().rawFor(player, "JOIN-EFFECTS.MENU.NONE") : selected.display()
            );
        });

        menus.internals().register("joineffects.select", (player, argument, ctx, service) -> {
            JoinEffectsService effects = effects(plugin);
            JoinCosmetic cosmetic = effects == null ? null : effects.cosmetic(argument);
            if (cosmetic == null) return;
            if (!cosmetic.usableBy(player)) {
                plugin.sounds().play(player, "DENY");
                player.sendMessage(plugin.language().rawFor(player, "JOIN-EFFECTS.LOCKED"));
                return;
            }
            effects.select(player, cosmetic);
            plugin.sounds().play(player, "SUCCESS");
            player.sendMessage(
                plugin.language().rawFor(player, "JOIN-EFFECTS.SELECTED", Map.of("display", cosmetic.display()))
            );
            service.refresh(player);
        });

        menus.internals().register("joineffects.clear", (player, argument, ctx, service) -> {
            JoinEffectsService effects = effects(plugin);
            if (effects == null) return;
            effects.select(player, null);
            player.sendMessage(plugin.language().rawFor(player, "JOIN-EFFECTS.CLEARED"));
            service.refresh(player);
        });
    }

    private static Map<String, String> row(
        IoriCorePlugin plugin,
        Player player,
        JoinCosmetic cosmetic,
        JoinCosmetic selected
    ) {
        boolean active = selected != null && selected.id().equals(cosmetic.id());
        String state = active ? "SELECTED" : cosmetic.usableBy(player) ? "CLICK" : "LOCKED";
        Map<String, String> row = new HashMap<>();
        row.put("id", cosmetic.id());
        row.put("display", cosmetic.display());
        row.put("description", String.join(" ", cosmetic.description()));
        row.put("status", plugin.language().rawFor(player, "JOIN-EFFECTS.MENU.STATUS-" + state));
        row.put("action", plugin.language().rawFor(player, "JOIN-EFFECTS.MENU.ACTION-" + state));
        row.put("glow", String.valueOf(active));
        if (cosmetic.icon() != null) {
            row.put("material", cosmetic.icon().material().name());
            row.put("material-fallback", cosmetic.icon().material().name());
            row.put("item-data", String.valueOf(cosmetic.icon().data()));
        }
        return row;
    }

    private static JoinEffectsService effects(IoriCorePlugin plugin) {
        if (plugin.modules() == null) return null;
        JoinEffectsModule module = plugin.modules().get(ModuleId.JOIN_EFFECTS);
        return module == null ? null : module.service();
    }
}
