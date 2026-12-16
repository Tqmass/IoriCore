package us.iorilabs.proxy.commands;

import java.util.List;
import java.util.Locale;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.staffreg.StaffRegService;

public final class StaffAuthCommand implements ProxyCommand {

    private static final List<String> ARGUMENTS = List.of("login", "password", "logout");

    private final IoriProxy proxy;

    public StaffAuthCommand(IoriProxy proxy) {
        this.proxy = proxy;
    }

    @Override
    public String name() {
        return "staffauth";
    }

    @Override
    public String permission() {
        return null;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        ProxyPlayer player =
            source.uuidOrNull() == null ? null : proxy.platform().findPlayerByUuid(source.uuidOrNull()).orElse(null);
        if (player == null) {
            source.sendMessage(proxy.language().raw("general.player_only"));
            return;
        }

        StaffRegService staff = proxy.staffReg();
        String argument = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length == 0) staff.requestAgain(player);
        else if ("login".equals(argument) && args.length == 2) staff.login(player, args[1]);
        else if ("password".equals(argument) && args.length == 3) staff.changePassword(player, args[1], args[2]);
        else if ("logout".equals(argument)) staff.logout(player);
        else for (String line : proxy.language().rawList("staff-auth.usage", player.protocolVersion())) {
            player.sendMessage(line);
        }
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length > 1 || source.uuidOrNull() == null) return List.of();
        if (proxy.staffReg().sessionState(source.uuidOrNull()).isEmpty()) return List.of();

        String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        return ARGUMENTS.stream()
            .filter(argument -> argument.startsWith(prefix))
            .toList();
    }
}
