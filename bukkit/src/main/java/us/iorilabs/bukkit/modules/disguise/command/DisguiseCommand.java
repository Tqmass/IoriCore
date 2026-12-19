package us.iorilabs.bukkit.modules.disguise.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.menu.api.yaml.internal.DisguiseMenuInternals;
import us.iorilabs.bukkit.modules.disguise.DisguiseModule;
import us.iorilabs.bukkit.modules.disguise.DisguiseService;
import us.iorilabs.bukkit.modules.disguise.DisguiseType;
import us.iorilabs.bukkit.ranks.Rank;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class DisguiseCommand extends CommandParent {

    public static final String MENU = "disguise";
    private static final String CUSTOM = "ioricore.disguise.custom";

    private final IoriCorePlugin plugin;
    private final CoreLanguage language;
    private final DisguiseModule module;

    public DisguiseCommand(IoriCorePlugin plugin, DisguiseModule module) {
        super("disguise", Arrays.asList("dis", "disfraz"), "ioricore.disguise");
        this.plugin = plugin;
        this.language = plugin.language();
        this.module = module;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        Player player = source.uuidOrNull() == null ? null : Bukkit.getPlayer(source.uuidOrNull());
        DisguiseService service = module.service();
        if (player == null || service == null) {
            source.sendMessage(language.raw(source, "GENERAL.PLAYER-ONLY"));
            return;
        }
        if (args.length == 0) {
            plugin.yamlMenus().open(player, MENU);
            return;
        }
        if ("off".equalsIgnoreCase(args[0])) {
            source.sendMessage(
                language.raw(source, service.undisguise(player) ? "DISGUISE.REMOVED" : "DISGUISE.NOT-DISGUISED")
            );
            return;
        }

        DisguiseType type = service.type(args[0]);
        if (type != null) {
            if (!type.usableBy(player)) {
                source.sendMessage(language.raw(source, "DISGUISE.LOCKED"));
                return;
            }
            start(player, service, type.name(), type.skinOwner(), type, args.length > 1 ? args[1] : null);
            return;
        }

        if (!service.allowCustom() || !(source.hasPermission(CUSTOM) || source.hasPermission("ioricore.admin"))) {
            source.sendMessage(language.raw(source, "DISGUISE.CUSTOM-DENIED"));
            return;
        }
        start(player, service, args[0], args.length > 1 ? args[1] : args[0], null, args.length > 2 ? args[2] : null);
    }

    private void start(
        Player player,
        DisguiseService service,
        String name,
        String skin,
        DisguiseType type,
        String rankName
    ) {
        String problem = service.problem(player, name);
        if (problem != null) {
            player.sendMessage(language.rawFor(player, problem, Map.of("name", name)));
            return;
        }

        List<Rank> ranks = service.ranksFor(player);
        if (rankName == null && ranks.size() > 1) {
            String typeId = type == null ? null : type.id();
            plugin
                .yamlMenus()
                .open(player, DisguiseMenuInternals.RANK_MENU, DisguiseMenuInternals.context(name, skin, typeId));
            return;
        }

        Rank rank = rankName == null ? (ranks.isEmpty() ? null : ranks.get(0)) : service.rank(player, rankName);
        if (rankName != null && rank == null) {
            player.sendMessage(language.rawFor(player, "DISGUISE.INVALID-RANK", Map.of("rank", rankName)));
            return;
        }
        service.disguise(player, name, skin, type == null ? null : type.fixedSkin(), rank);
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (module.service() == null) return out;
        if (args.length > 1) {
            Player player = source.uuidOrNull() == null ? null : Bukkit.getPlayer(source.uuidOrNull());
            String partial = args[args.length - 1].toLowerCase(Locale.ROOT);
            if (player == null || args.length > 3) return out;
            for (Rank rank : module.service().ranksFor(player)) {
                if (rank.name().toLowerCase(Locale.ROOT).startsWith(partial)) out.add(rank.name());
            }
            return out;
        }
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if ("off".startsWith(typed)) out.add("off");
        return out;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        for (String line : language.list(source, "DISGUISE.USAGE")) source.sendMessage(line);
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
