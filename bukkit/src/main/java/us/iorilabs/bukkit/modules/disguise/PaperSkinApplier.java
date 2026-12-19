package us.iorilabs.bukkit.modules.disguise;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;

// ~ Servidores Paper modernos: cambia solo la skin con la API de perfiles. El nombre del perfil no se toca.
final class PaperSkinApplier {

    private static final String TEXTURES = "textures";

    private final Class<?> profileType;
    private final Class<?> propertyType;
    private final Map<UUID, Skin> originals = new ConcurrentHashMap<>();

    private PaperSkinApplier(Class<?> profileType, Class<?> propertyType) {
        this.profileType = profileType;
        this.propertyType = propertyType;
    }

    static PaperSkinApplier create() {
        try {
            Class<?> profile = Class.forName("com.destroystokyo.paper.profile.PlayerProfile");
            Class<?> property = Class.forName("com.destroystokyo.paper.profile.ProfileProperty");
            Player.class.getMethod("setPlayerProfile", profile);
            return new PaperSkinApplier(profile, property);
        } catch (ReflectiveOperationException | LinkageError ex) {
            return null;
        }
    }

    void apply(Player player, Skin skin) {
        try {
            Object profile = Player.class.getMethod("getPlayerProfile").invoke(player);
            originals.computeIfAbsent(player.getUniqueId(), id -> current(profile));
            set(player, profile, skin);
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
    }

    void restore(Player player) {
        Skin original = originals.remove(player.getUniqueId());
        if (original == null) return;
        try {
            set(player, Player.class.getMethod("getPlayerProfile").invoke(player), original);
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
    }

    void forget(UUID id) {
        originals.remove(id);
    }

    private void set(Player player, Object profile, Skin skin) throws ReflectiveOperationException {
        profileType.getMethod("removeProperty", String.class).invoke(profile, TEXTURES);
        if (skin.valid()) {
            Object property = propertyType
                .getConstructor(String.class, String.class, String.class)
                .newInstance(TEXTURES, skin.value(), skin.signature());
            profileType.getMethod("setProperty", propertyType).invoke(profile, property);
        }
        Player.class.getMethod("setPlayerProfile", profileType).invoke(player, profile);
    }

    private Skin current(Object profile) {
        try {
            Collection<?> properties = (Collection<?>) profileType.getMethod("getProperties").invoke(profile);
            for (Object property : properties) {
                Method name = propertyType.getMethod("getName");
                if (!TEXTURES.equals(name.invoke(property))) continue;
                return new Skin(
                    (String) propertyType.getMethod("getValue").invoke(property),
                    (String) propertyType.getMethod("getSignature").invoke(property)
                );
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return new Skin("", null);
    }
}
