package us.iorilabs.bukkit.modules.staffmode.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.modules.staffmode.StaffModeService;
import us.iorilabs.bukkit.modules.staffmode.freeze.FreezeService;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

@Getter
@Accessors(fluent = true)
public final class FreezeCommand extends CommandParent {

    private final CoreLanguage language;
    private final StaffModeService staffMode;

    public FreezeCommand(CoreLanguage language, StaffModeService staffMode) {
        super("freeze", Arrays.asList("ss", "halt", "congelar"), FreezeService.STAFF_PERM);
        this.language = language;
        this.staffMode = staffMode;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (!source.hasPermission(FreezeService.STAFF_PERM) && !source.hasPermission("ioricore.admin")) {
            source.sendMessage(language.raw(source, "GENERAL.NO-PERMISSION"));
            return;
        }
        Player staff = EssentialsPlayers.player(source);
        if (staff == null) {
            source.sendMessage(language.raw(source, "GENERAL.PLAYER-ONLY"));
            return;
        }
        if (args.length == 0 || args[0].trim().isEmpty()) {
            sendUsage(source);
            return;
        }
        Player target = EssentialsPlayers.findOnline(source, args[0]);
        if (target == null) {
            source.sendMessage(language.raw(source, "STAFF-MODE.PLAYER-NOT-FOUND", Map.of("player", args[0])));
            return;
        }
        staffMode.toggleFreeze(staff, target);
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1) return Collections.emptyList();
        return EssentialsPlayers.suggestOnline(source, args.length == 0 ? "" : args[0]);
    }

    @Override
    protected void sendUsage(CommandSource source) {
        source.sendMessage(language.raw(source, "STAFF-MODE.FREEZE-USAGE"));
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
