package us.iorilabs.proxy.commands;

import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.discord.link.DiscordLinkService;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.utilities.ColorUtil;

public final class SyncCommand implements ProxyCommand {

    private static final int COPY_PROTOCOL = 573;

    private final IoriProxy proxy;
    private final DiscordLinkService links;

    public SyncCommand(IoriProxy proxy, DiscordLinkService links) {
        this.proxy = proxy;
        this.links = links;
    }

    @Override
    public String name() {
        return "sync";
    }

    @Override
    public String permission() {
        return proxy.configs().commands().permission("sync");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        ProxyPlayer player =
            source.uuidOrNull() == null ? null : proxy.platform().findPlayerByUuid(source.uuidOrNull()).orElse(null);
        if (player == null) {
            source.sendMessage(proxy.language().raw("general.player_only"));
            return;
        }
        if (!links.available()) {
            player.sendMessage(proxy.language().rawFor(player, "sync.unavailable"));
            return;
        }

        long wait = links.cooldownRemaining(player.uuid());
        if (wait > 0L) {
            player.sendMessage(
                proxy.language().rawFor(player, "sync.cooldown", Map.of("seconds", String.valueOf(wait)))
            );
            return;
        }

        proxy
            .platform()
            .asyncExecutor()
            .execute(() -> {
                if (links.discordId(player.uuid()).isPresent()) {
                    player.sendMessage(proxy.language().rawFor(player, "sync.already_linked"));
                    return;
                }

                links.requestCode(player, code -> {
                    if (code.isEmpty()) {
                        player.sendMessage(proxy.language().rawFor(player, "sync.unavailable"));
                        return;
                    }

                    Map<String, String> ph = Map.of(
                        "code",
                        code.get(),
                        "minutes",
                        String.valueOf(Math.max(1, links.codeTtlSeconds() / 60))
                    );
                    // ~ Copiar al portapapeles existe desde 1.15; antes el clic deja el código escrito en el chat.
                    ClickEvent click =
                        player.protocolVersion() >= COPY_PROTOCOL
                            ? ClickEvent.copyToClipboard(code.get())
                            : ClickEvent.suggestCommand(code.get());
                    HoverEvent<Component> hover = HoverEvent.showText(
                        ColorUtil.parse(proxy.language().rawFor(player, "sync.code_hover"))
                    );
                    for (String line : proxy.language().rawList("sync.code", ph, player.protocolVersion())) {
                        Component text = ColorUtil.parse(line);
                        player.sendMessage(line.contains(code.get()) ? text.clickEvent(click).hoverEvent(hover) : text);
                    }
                });
            });
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        return List.of();
    }
}
