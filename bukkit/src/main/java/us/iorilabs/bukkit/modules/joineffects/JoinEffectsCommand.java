package us.iorilabs.bukkit.modules.joineffects;

import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class JoinEffectsCommand extends CommandParent {

    private static final String PERMISSION = "ioricore.joineffects";

    private final CoreLanguage language;
    private final JoinEffectsModule module;

    public JoinEffectsCommand(IoriCorePlugin plugin, JoinEffectsModule module) {
        super("joineffects", List.of("joineffect"), PERMISSION);
        this.language = plugin.language();
        this.module = module;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (!source.hasPermission(PERMISSION) && !source.hasPermission("ioricore.admin")) {
            source.sendMessage(noPermissionMessage());
            return;
        }
        Player player = source.uuidOrNull() == null ? null : Bukkit.getPlayer(source.uuidOrNull());
        if (player == null || args.length == 0 || module.service() == null) {
            sendUsage(source);
            return;
        }
        if (!module.service().preview(player, args[0])) {
            source.sendMessage(language.raw(source, "JOIN-EFFECTS.UNKNOWN", "name", args[0]));
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1 || module.service() == null) return List.of();
        String typed = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        return module
            .service()
            .names()
            .stream()
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
            .toList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        source.sendMessage(language.raw(source, "JOIN-EFFECTS.USAGE"));
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
