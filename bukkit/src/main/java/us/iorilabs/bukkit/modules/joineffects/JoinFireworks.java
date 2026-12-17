package us.iorilabs.bukkit.modules.joineffects;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.entity.Firework;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.metadata.FixedMetadataValue;
import us.iorilabs.bukkit.IoriCorePlugin;

@RequiredArgsConstructor
final class JoinFireworks implements Listener {

    private static final String MARK = "ioricore-join-firework";

    private final IoriCorePlugin plugin;

    void launch(Location at, List<Color> colors) {
        FireworkEffect.Type[] types = FireworkEffect.Type.values();
        FireworkEffect effect = FireworkEffect.builder()
            .with(types[ThreadLocalRandom.current().nextInt(types.length)])
            .withColor(colors.isEmpty() ? List.of(Color.AQUA, Color.WHITE) : colors)
            .withFade(Color.WHITE)
            .trail(true)
            .flicker(true)
            .build();
        Firework firework = at.getWorld().spawn(at, Firework.class);
        firework.setMetadata(MARK, new FixedMetadataValue(plugin, true));
        FireworkMeta meta = firework.getFireworkMeta();
        meta.addEffect(effect);
        meta.setPower(0);
        firework.setFireworkMeta(meta);
        Bukkit.getScheduler().runTaskLater(plugin, firework::detonate, 12L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager().hasMetadata(MARK)) event.setCancelled(true);
    }
}
