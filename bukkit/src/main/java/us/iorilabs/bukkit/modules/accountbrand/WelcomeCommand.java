package us.iorilabs.bukkit.modules.accountbrand;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.proxy.commands.CommandParent;
import us.iorilabs.proxy.commands.CommandSource;

public final class WelcomeCommand extends CommandParent {

    private final CoreLanguage language;
    private final WelcomeService welcome;

    public WelcomeCommand(IoriCorePlugin plugin, WelcomeService welcome) {
        super("welcome", List.of("wc", "bienvenida", "bienvenido"), "ioricore.welcome");
        this.language = plugin.language();
        this.welcome = welcome;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        Player greeter = source.uuidOrNull() == null ? null : Bukkit.getPlayer(source.uuidOrNull());
        if (greeter == null || args.length == 0) {
            sendUsage(source);
            return;
        }
        String problem = welcome.greet(greeter, Bukkit.getPlayerExact(args[0]));
        if (problem != null) source.sendMessage(language.raw(source, problem, "player", args[0]));
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return List.of();
    }

    @Override
    protected void sendUsage(CommandSource source) {
        source.sendMessage(language.raw(source, "ACCOUNT-BRAND.WELCOME.USAGE"));
    }

    @Override
    protected String noPermissionMessage() {
        return language.raw("GENERAL.NO-PERMISSION");
    }
}
