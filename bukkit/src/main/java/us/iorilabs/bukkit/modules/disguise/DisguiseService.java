package us.iorilabs.bukkit.modules.disguise;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.util.DisplayYaml;

@Accessors(fluent = true)
public final class DisguiseService {

    private static final String FILE = "disguise.yml";

    private final IoriCorePlugin plugin;
    private final SkinFetcher fetcher = new SkinFetcher();
    private final ProfilePacketRewriter rewriter = ProfilePacketRewriter.create();
    private final PaperSkinApplier paper = rewriter == null ? PaperSkinApplier.create() : null;
    private final Set<String> blockedNames = new HashSet<>();
    private final Set<UUID> pending = Collections.synchronizedSet(new HashSet<>());

    @Getter
    private List<DisguiseType> types = Collections.emptyList();

    @Getter
    private boolean allowCustom;

    public DisguiseService(IoriCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        FileConfiguration yaml = DisplayYaml.load(plugin, FILE);

        allowCustom = yaml.getBoolean("SETTINGS.ALLOW-CUSTOM", true);
        blockedNames.clear();
        for (String name : yaml.getStringList("SETTINGS.BLOCKED-NAMES")) {
            blockedNames.add(name.toLowerCase(Locale.ROOT));
        }

        List<DisguiseType> loaded = new ArrayList<>();
        ConfigurationSection section = yaml.getConfigurationSection("TYPES");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection entry = section.getConfigurationSection(key);
                DisguiseType type = entry == null ? null : DisguiseType.from(entry);
                if (type == null) plugin
                    .getLogger()
                    .warning(FILE + " · TYPES." + key + ": NAME no válido (3-16, letras, números y _)");
                else loaded.add(type);
            }
        }
        types = Collections.unmodifiableList(loaded);
        for (Player online : Bukkit.getOnlinePlayers()) handleJoin(online);
    }

    // ~ true = aquí se cambia también el nombre sobre la cabeza y la skin para todos (servidores 1.8 – 1.19.2).
    public boolean fullSupport() {
        return rewriter != null;
    }

    public DisguiseType type(String id) {
        for (DisguiseType type : types) {
            if (type.id().equalsIgnoreCase(id)) return type;
        }
        return null;
    }

    // ~ Clave del mensaje que explica por qué ese nombre no vale, o null si se puede usar.
    public String problem(Player player, String name) {
        if (!Disguises.validName(name)) return "DISGUISE.INVALID-NAME";
        if (blockedNames.contains(name.toLowerCase(Locale.ROOT))) return "DISGUISE.NAME-BLOCKED";
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && !online.equals(player)) return "DISGUISE.NAME-ONLINE";
        Player other = Disguises.find(name);
        if (other != null && !other.equals(player)) return "DISGUISE.NAME-ONLINE";
        return null;
    }

    public void disguise(Player player, String name, String skinOwner, Skin fixedSkin) {
        UUID id = player.getUniqueId();
        if (!pending.add(id)) return;
        player.sendMessage(
            plugin.language().rawFor(player, "DISGUISE.APPLYING", Map.of("name", name, "skin", skinOwner))
        );

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Skin skin = fixedSkin != null ? fixedSkin : fetcher.fetch(skinOwner);
            Bukkit.getScheduler().runTask(plugin, () -> {
                pending.remove(id);
                if (!player.isOnline()) return;
                String problem = problem(player, name);
                if (problem != null) {
                    player.sendMessage(plugin.language().rawFor(player, problem, Map.of("name", name)));
                    return;
                }
                apply(player, new Disguise(name, skinOwner, skin));
                player.sendMessage(
                    plugin
                        .language()
                        .rawFor(
                            player,
                            skin == null ? "DISGUISE.APPLIED-NO-SKIN" : "DISGUISE.APPLIED",
                            Map.of("name", name, "skin", skinOwner)
                        )
                );
                if (!fullSupport()) player.sendMessage(plugin.language().rawFor(player, "DISGUISE.LIMITED"));
            });
        });
    }

    public boolean undisguise(Player player) {
        if (Disguises.remove(player.getUniqueId()) == null) return false;
        player.setDisplayName(player.getName());
        player.setPlayerListName(player.getName());
        if (rewriter != null) refresh(player);
        else if (paper != null) paper.restore(player);
        return true;
    }

    void handleJoin(Player player) {
        if (rewriter != null) rewriter.inject(player);
    }

    void handleQuit(Player player) {
        Disguises.remove(player.getUniqueId());
        pending.remove(player.getUniqueId());
        if (paper != null) paper.forget(player.getUniqueId());
    }

    void shutdown() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            undisguise(online);
            if (rewriter != null) rewriter.eject(online);
        }
        Disguises.clear();
    }

    private void apply(Player player, Disguise disguise) {
        Disguises.put(player.getUniqueId(), disguise);
        player.setDisplayName(disguise.name());
        player.setPlayerListName(disguise.name());
        if (rewriter != null) refresh(player);
        else if (paper != null && disguise.skin() != null) paper.apply(player, disguise.skin());
        plugin
            .getLogger()
            .info("Disguise · " + player.getName() + " -> " + disguise.name() + " (skin " + disguise.skinOwner() + ")");
    }

    // ~ Ocultar y volver a mostrar obliga a cada cliente a recibir de nuevo el perfil (ya con el disfraz).
    @SuppressWarnings("deprecation")
    private void refresh(Player player) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer.equals(player) || !viewer.canSee(player)) continue;
            viewer.hidePlayer(player);
            viewer.showPlayer(player);
        }
        rewriter.resend(player);
    }
}
