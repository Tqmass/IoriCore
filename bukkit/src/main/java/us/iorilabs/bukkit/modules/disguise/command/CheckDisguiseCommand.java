package us.iorilabs.bukkit.modules.disguise.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.modules.disguise.Disguise;
import us.iorilabs.bukkit.modules.disguise.Disguises;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class CheckDisguiseCommand extends CommandParent {

    private final CoreLanguage language;

    public CheckDisguiseCommand(IoriCorePlugin plugin) {
        super("checkdisguise", Arrays.asList("checkd", "disguises"), "ioricore.disguise.check");
        this.language = plugin.language();
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (!Disguises.any()) {
            source.sendMessage(language.raw(source, "DISGUISE.CHECK-NONE"));
            return;
        }
        source.sendMessage(
            language.raw(source, "DISGUISE.CHECK-HEADER", Map.of("count", String.valueOf(Disguises.all().size())))
        );
        for (Map.Entry<UUID, Disguise> entry : Disguises.all().entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;
            source.sendMessage(
                language.raw(
                    source,
                    "DISGUISE.CHECK-LINE",
                    Map.of(
                        "player",
                        player.getName(),
                        "name",
                        entry.getValue().name(),
                        "skin",
                        entry.getValue().skinOwner(),
                        "rank",
                        entry.getValue().rank()
                    )
                )
            );
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return Collections.emptyList();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        source.sendMessage(language.raw(source, "DISGUISE.CHECK-NONE"));
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
