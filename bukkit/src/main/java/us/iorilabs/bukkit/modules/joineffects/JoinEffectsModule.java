package us.iorilabs.bukkit.modules.joineffects;

import java.util.function.BiConsumer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.commands.BukkitCommandBridge;
import us.iorilabs.bukkit.modules.CoreModule;
import us.iorilabs.bukkit.modules.ModuleToggle;

@RequiredArgsConstructor
public final class JoinEffectsModule implements CoreModule {

    private final IoriCorePlugin plugin;
    private BiConsumer<Player, PlayerProfilePayload> welcome;
    private BiConsumer<Player, PlayerProfilePayload> cosmetic;
    private JoinFireworks fireworks;

    @Getter
    @Accessors(fluent = true)
    private JoinEffectsService service;

    @Override
    public ModuleId id() {
        return ModuleId.JOIN_EFFECTS;
    }

    @Override
    public boolean enabled() {
        return ModuleToggle.enabled(plugin.settings(), id());
    }

    @Override
    public void enable() {
        fireworks = new JoinFireworks(plugin);
        Bukkit.getPluginManager().registerEvents(fireworks, plugin);
        service = new JoinEffectsService(plugin, fireworks);
        welcome = service::welcome;
        plugin.arrivals().subscribe(welcome);
        cosmetic = service::cosmetic;
        plugin.arrivals().subscribe(cosmetic);
        BukkitCommandBridge.register(plugin, new JoinEffectsCommand(plugin, this));
    }

    @Override
    public void disable() {
        if (welcome != null && plugin.arrivals() != null) plugin.arrivals().unsubscribe(welcome);
        if (cosmetic != null && plugin.arrivals() != null) plugin.arrivals().unsubscribe(cosmetic);
        if (fireworks != null) HandlerList.unregisterAll(fireworks);
        if (service != null) service.stop();
        welcome = null;
        cosmetic = null;
        fireworks = null;
        service = null;
    }
}
