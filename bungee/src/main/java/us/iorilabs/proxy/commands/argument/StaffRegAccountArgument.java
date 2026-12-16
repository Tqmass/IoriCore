package us.iorilabs.proxy.commands.argument;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.commands.CommandArgument;
import us.iorilabs.proxy.commands.CommandSource;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.staffreg.StaffRegService.ActionResult;

public final class StaffRegAccountArgument extends CommandArgument {

    private final IoriProxy proxy;
    private final int arguments;
    private final Action action;

    public StaffRegAccountArgument(IoriProxy proxy, String name, int arguments, Action action) {
        super(name, null);
        this.proxy = proxy;
        this.arguments = arguments;
        this.action = action;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (args.length != arguments) {
            proxy.language().rawList("staffreg.usage").forEach(source::sendMessage);
            return;
        }

        action
            .run(args, source.uuidOrNull())
            .thenAccept(result ->
                proxy.language().rawList(result.messageKey(), result.placeholders()).forEach(source::sendMessage)
            );
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length != 1) return List.of();

        String prefix = args[0].toLowerCase(Locale.ROOT);
        return proxy
            .platform()
            .onlinePlayers()
            .stream()
            .map(ProxyPlayer::name)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
            .limit(20)
            .toList();
    }

    @FunctionalInterface
    public interface Action {
        CompletableFuture<ActionResult> run(String[] args, UUID actor);
    }
}
