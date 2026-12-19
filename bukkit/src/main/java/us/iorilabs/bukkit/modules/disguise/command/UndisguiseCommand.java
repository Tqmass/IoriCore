package us.iorilabs.bukkit.modules.disguise.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.modules.disguise.DisguiseModule;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class UndisguiseCommand extends CommandParent {

    private final CoreLanguage language;
    private final DisguiseModule module;

    public UndisguiseCommand(IoriCorePlugin plugin, DisguiseModule module) {
        super("undisguise", Arrays.asList("undis", "und"), "ioricore.disguise");
        this.language = plugin.language();
        this.module = module;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        Player player = source.uuidOrNull() == null ? null : Bukkit.getPlayer(source.uuidOrNull());
        if (player == null || module.service() == null) {
            source.sendMessage(language.raw(source, "GENERAL.PLAYER-ONLY"));
            return;
        }
        source.sendMessage(
            language.raw(source, module.service().undisguise(player) ? "DISGUISE.REMOVED" : "DISGUISE.NOT-DISGUISED")
        );
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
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
