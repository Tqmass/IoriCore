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
import us.iorilabs.bukkit.ranks.Rank;
import us.iorilabs.bukkit.ranks.RankDisplay;

public final class DisguiseMenuInternals {

    private DisguiseMenuInternals() {}

    public static final String RANK_MENU = "disguise-rank";
    private static final String NAME = "disguise-name";
    private static final String SKIN = "disguise-skin";
    private static final String TYPE = "disguise-type";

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
            List<Rank> ranks = service.ranksFor(player);
            if (ranks.size() > 1) {
                menu.open(player, RANK_MENU, context(type.name(), type.skinOwner(), type.id()));
                return;
            }
            player.closeInventory();
            plugin.sounds().play(player, "SUCCESS");
            service.disguise(
                player,
                type.name(),
                type.skinOwner(),
                type.fixedSkin(),
                ranks.isEmpty() ? null : ranks.get(0)
            );
        });

        menus.dynamics().register("disguise.ranks", (player, ctx) -> {
            DisguiseService service = service(plugin);
            if (service == null) return List.of();
            List<Map<String, String>> out = new ArrayList<>();
            for (Rank rank : service.ranksFor(player)) {
                Map<String, String> row = new HashMap<>();
                row.put("id", rank.name());
                row.put("rank", rank.display());
                String prefix = RankDisplay.of(rank).prefix();
                row.put("rank-prefix", prefix == null ? "" : prefix);
                row.put("name", ctx.getOrDefault(NAME, player.getName()));
                out.add(row);
            }
            return out;
        });

        menus.internals().register("disguise.rank", (player, argument, ctx, menu) -> {
            DisguiseService service = service(plugin);
            String name = ctx.get(NAME);
            Rank rank = service == null || name == null ? null : service.rank(player, argument);
            if (rank == null) return;

            String problem = service.problem(player, name);
            if (problem != null) {
                plugin.sounds().play(player, "DENY");
                player.sendMessage(plugin.language().rawFor(player, problem, Map.of("name", name)));
                return;
            }
            DisguiseType type = service.type(ctx.getOrDefault(TYPE, ""));
            player.closeInventory();
            plugin.sounds().play(player, "SUCCESS");
            service.disguise(player, name, ctx.getOrDefault(SKIN, name), type == null ? null : type.fixedSkin(), rank);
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

    public static Map<String, String> context(String name, String skin, String typeId) {
        Map<String, String> ctx = new HashMap<>();
        ctx.put(NAME, name);
        ctx.put(SKIN, skin);
        ctx.put(TYPE, typeId == null ? "" : typeId);
        return ctx;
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
