package us.iorilabs.bukkit.modules.joineffects;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import us.iorilabs.api.messaging.PlayerProfilePayload;
import us.iorilabs.api.modules.ModuleId;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.fx.ParticleService;
import us.iorilabs.bukkit.modules.core.vanish.VanishVisibility;
import us.iorilabs.bukkit.modules.settings.PlayerSettings;
import us.iorilabs.bukkit.modules.settings.PlayerSettingsModule;
import us.iorilabs.bukkit.modules.settings.PlayerSettingsStore;
import us.iorilabs.bukkit.profile.ArrivalService;
import us.iorilabs.bukkit.util.BoardPlaceholders;
import us.iorilabs.bukkit.util.ColorUtil;
import us.iorilabs.bukkit.util.DisplayYaml;
import us.iorilabs.bukkit.util.ItemToken;
import us.iorilabs.bukkit.util.PlaceholderApiBridge;

public final class JoinEffectsService {

    private static final String FILE = "join-effects.yml";
    private static final Pattern HEX = Pattern.compile("#([0-9A-Fa-f]{6})");

    private final IoriCorePlugin plugin;
    private final JoinFireworks fireworks;
    private final JoinBossBars bossBars;
    private final ParticleService particles = new ParticleService();
    private final Map<UUID, Long> readyAt = new ConcurrentHashMap<>();
    private final List<JoinSequence> sequences = new ArrayList<>();
    private final Map<String, JoinCosmetic> cosmetics = new LinkedHashMap<>();
    private final Map<UUID, Long> cosmeticReadyAt = new ConcurrentHashMap<>();
    private final Set<Item> dropped = new HashSet<>();
    private int cosmeticCooldownSeconds;
    private boolean running = true;

    JoinEffectsService(IoriCorePlugin plugin, JoinFireworks fireworks) {
        this.plugin = plugin;
        this.fireworks = fireworks;
        this.bossBars = new JoinBossBars(plugin);
        load();
    }

    private void load() {
        FileConfiguration yaml = DisplayYaml.load(plugin, FILE);
        cosmeticCooldownSeconds = Math.max(0, yaml.getInt("EFFECTS-COOLDOWN", 30));
        ConfigurationSection root = yaml.getConfigurationSection("SEQUENCES");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section == null || !section.getBoolean("ENABLED", true)) continue;
                sequences.add(JoinSequence.read(section, plugin.getLogger()));
            }
        }
        ConfigurationSection effects = yaml.getConfigurationSection("EFFECTS");
        if (effects == null) return;
        for (String id : effects.getKeys(false)) {
            ConfigurationSection section = effects.getConfigurationSection(id);
            if (section == null || !section.getBoolean("ENABLED", true)) continue;
            JoinCosmetic cosmetic = JoinCosmetic.read(section, plugin.getLogger());
            cosmetics.put(cosmetic.id(), cosmetic);
        }
    }

    void stop() {
        running = false;
        bossBars.clear();
        dropped.forEach(Item::remove);
        dropped.clear();
    }

    public List<String> names() {
        List<String> names = new ArrayList<>();
        sequences.forEach(sequence -> names.add(sequence.id()));
        names.addAll(cosmetics.keySet());
        for (JoinEffect effect : JoinEffect.values()) names.add(effect.name().toLowerCase());
        return names;
    }

    public void welcome(Player player, PlayerProfilePayload profile) {
        if (VanishVisibility.vanished(plugin, player.getUniqueId())) return;

        long now = System.currentTimeMillis();
        readyAt.values().removeIf(ready -> ready <= now);
        boolean first = profile.networkJoin() && ArrivalService.firstJoin(profile);
        if (!first && readyAt.containsKey(player.getUniqueId())) return;

        JoinSequence sequence = choose(player, first);
        if (sequence == null) return;
        if (sequence.cooldownSeconds() > 0) {
            readyAt.put(player.getUniqueId(), now + sequence.cooldownSeconds() * 1000L);
        }
        play(player, sequence);
    }

    public void cosmetic(Player player, PlayerProfilePayload profile) {
        if (VanishVisibility.vanished(plugin, player.getUniqueId())) return;
        JoinCosmetic cosmetic = selected(player);
        if (cosmetic == null || !cosmetic.usableBy(player)) return;

        long now = System.currentTimeMillis();
        cosmeticReadyAt.values().removeIf(ready -> ready <= now);
        if (cosmeticReadyAt.containsKey(player.getUniqueId())) return;
        if (cosmeticCooldownSeconds > 0) {
            cosmeticReadyAt.put(player.getUniqueId(), now + cosmeticCooldownSeconds * 1000L);
        }
        play(player, cosmetic.steps(), 20);
    }

    public List<JoinCosmetic> cosmetics() {
        return List.copyOf(cosmetics.values());
    }

    public JoinCosmetic cosmetic(String id) {
        return id == null ? null : cosmetics.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public JoinCosmetic selected(Player player) {
        PlayerSettingsStore store = settings();
        return store == null ? null : cosmetic(store.get(player.getUniqueId()).joinEffect());
    }

    public boolean select(Player player, JoinCosmetic cosmetic) {
        PlayerSettingsStore store = settings();
        if (store == null) return false;
        PlayerSettings data = store.get(player.getUniqueId());
        data.joinEffect(cosmetic == null ? null : cosmetic.id());
        store.save(data);
        if (cosmetic != null) play(player, cosmetic.steps(), 0);
        return true;
    }

    private PlayerSettingsStore settings() {
        if (plugin.modules() == null) return null;
        PlayerSettingsModule module = plugin.modules().get(ModuleId.PLAYER_SETTINGS);
        return module == null ? null : module.store();
    }

    public boolean preview(Player player, String name) {
        JoinEffect effect = JoinEffect.of(name);
        if (effect != null) {
            animate(player, effect, List.of());
            return true;
        }
        for (JoinSequence sequence : sequences) {
            if (!sequence.id().equalsIgnoreCase(name)) continue;
            play(player, sequence);
            return true;
        }
        JoinCosmetic cosmetic = cosmetic(name);
        if (cosmetic == null) return false;
        play(player, cosmetic.steps(), 0);
        return true;
    }

    private JoinSequence choose(Player player, boolean first) {
        List<JoinSequence> best = new ArrayList<>();
        for (JoinSequence sequence : sequences) {
            if (!sequence.matches(player, first)) continue;
            if (!best.isEmpty() && best.get(0).priority() > sequence.priority()) continue;
            if (!best.isEmpty() && best.get(0).priority() < sequence.priority()) best.clear();
            best.add(sequence);
        }
        return best.isEmpty() ? null : best.get(ThreadLocalRandom.current().nextInt(best.size()));
    }

    private void play(Player player, JoinSequence sequence) {
        play(player, sequence.steps(), sequence.delay());
    }

    private void play(Player player, List<JoinStep> steps, int delay) {
        for (JoinStep step : steps) {
            Bukkit.getScheduler().runTaskLater(
                plugin,
                () -> {
                    if (running && player.isOnline()) run(player, step);
                },
                delay + step.tick()
            );
        }
    }

    private void run(Player player, JoinStep step) {
        String argument = step.argument();
        switch (step.action()) {
            case "title" -> title(player, argument);
            case "actionbar" -> plugin.actionBars().send(player, text(player, player, argument));
            case "message" -> player.sendMessage(text(player, player, argument));
            case "broadcast" -> {
                for (Player viewer : Bukkit.getOnlinePlayers()) viewer.sendMessage(text(player, viewer, argument));
            }
            case "sound" -> plugin.sounds().play(player, argument);
            case "soundall" -> plugin.sounds().playAt(player.getLocation(), argument);
            case "bossbar" -> bossBar(player, argument);
            case "firework" -> fireworks.launch(player.getLocation(), colors(argument));
            case "items" -> burst(player, argument);
            case "command" -> Bukkit.dispatchCommand(
                Bukkit.getConsoleSender(),
                argument.replace("{player}", player.getName())
            );
            case "effect" -> {
                JoinEffect effect = JoinEffect.of(argument.split("\\s+", 2)[0]);
                if (effect != null) animate(player, effect, colors(argument));
                else plugin.getLogger().warning(FILE + " · unknown effect '" + argument + "'");
            }
            default -> plugin.getLogger().warning(FILE + " · unknown action '" + step.action() + "'");
        }
    }

    private void animate(Player player, JoinEffect effect, List<Color> colors) {
        new BukkitRunnable() {
            private int tick;

            @Override
            public void run() {
                if (!running || !player.isOnline() || tick >= effect.duration()) {
                    cancel();
                    return;
                }
                effect.frame().draw(particles, player.getLocation(), tick++, colors);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void burst(Player player, String argument) {
        String[] parts = argument.trim().split("\\s+");
        int count = Math.max(1, Math.min(64, number(parts[0], 16)));
        List<ItemToken> items = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            ItemToken item = ItemToken.parse(parts[i]);
            if (item != null) items.add(item);
        }
        if (items.isEmpty()) return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location origin = player.getLocation().add(0, 1.2, 0);
        List<Item> spawned = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemStack stack = items.get(i % items.size()).stack();
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                // ~ a unique name keeps the server from merging the drops into one stack
                meta.setDisplayName(UUID.randomUUID().toString());
                stack.setItemMeta(meta);
            }
            Item item = origin.getWorld().dropItem(origin, stack);
            item.setPickupDelay(Short.MAX_VALUE);
            item.setVelocity(
                new Vector(random.nextDouble(-0.28, 0.28), random.nextDouble(0.3, 0.6), random.nextDouble(-0.28, 0.28))
            );
            spawned.add(item);
        }
        dropped.addAll(spawned);
        Bukkit.getScheduler().runTaskLater(
            plugin,
            () -> {
                spawned.forEach(Item::remove);
                dropped.removeAll(spawned);
            },
            50L
        );
    }

    private void title(Player player, String argument) {
        String[] parts = argument.split("\\|", -1);
        int[] times = { 10, 50, 15 };
        if (parts.length > 2) {
            String[] numbers = parts[2].trim().split("\\s+");
            for (int i = 0; i < Math.min(3, numbers.length); i++) times[i] = number(numbers[i], times[i]);
        }
        plugin
            .titles()
            .send(
                player,
                text(player, player, parts[0].trim()),
                parts.length > 1 ? text(player, player, parts[1].trim()) : "",
                times[0],
                times[1],
                times[2]
            );
    }

    private void bossBar(Player player, String argument) {
        String[] parts = argument.split("\\s+", 3);
        if (parts.length < 3) return;
        bossBars.show(player, text(player, player, parts[2]), parts[1], Math.max(1, number(parts[0], 5)));
    }

    private String text(Player player, Player viewer, String template) {
        String value = DisplayYaml.substitute(template, BoardPlaceholders.of(plugin, player));
        return ColorUtil.translate(PlaceholderApiBridge.set(player, value), plugin.language().protocolOf(viewer));
    }

    private static List<Color> colors(String argument) {
        List<Color> colors = new ArrayList<>();
        Matcher matcher = HEX.matcher(argument);
        while (matcher.find()) colors.add(Color.fromRGB(Integer.parseInt(matcher.group(1), 16)));
        return colors;
    }

    private static int number(String input, int fallback) {
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
