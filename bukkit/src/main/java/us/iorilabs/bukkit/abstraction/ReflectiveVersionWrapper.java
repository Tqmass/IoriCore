package us.iorilabs.bukkit.abstraction;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.abstraction.VersionWrapper;

public final class ReflectiveVersionWrapper implements VersionWrapper {

    private final String revision;
    private final Method serialize;
    private final Constructor<?> titleText;
    private final Constructor<?> titleTimes;
    private final Object titleAction;
    private final Object subtitleAction;
    private final Constructor<?> tabPacket;
    private final Field tabHeader;
    private final Field tabFooter;

    private ReflectiveVersionWrapper(String revision) throws ReflectiveOperationException {
        String nms = "net.minecraft.server." + revision + ".";
        Class<?> component = Class.forName(nms + "IChatBaseComponent");
        Class<?> title = Class.forName(nms + "PacketPlayOutTitle");
        Class<?> action = Class.forName(nms + "PacketPlayOutTitle$EnumTitleAction");
        Class<?> tab = Class.forName(nms + "PacketPlayOutPlayerListHeaderFooter");

        this.revision = revision;
        this.serialize = Class.forName(nms + "IChatBaseComponent$ChatSerializer").getMethod("a", String.class);
        this.titleText = title.getConstructor(action, component);
        this.titleTimes = title.getConstructor(int.class, int.class, int.class);
        this.titleAction = action.getField("TITLE").get(null);
        this.subtitleAction = action.getField("SUBTITLE").get(null);
        this.tabPacket = tab.getConstructor();
        this.tabHeader = tab.getDeclaredField("a");
        this.tabFooter = tab.getDeclaredField("b");
        tabHeader.setAccessible(true);
        tabFooter.setAccessible(true);
    }

    public static VersionWrapper create(String revision) {
        if (revision == null || !revision.matches("v1_(9|10|11|12)_R\\d")) return null;
        try {
            return new ReflectiveVersionWrapper(revision);
        } catch (ReflectiveOperationException | LinkageError ex) {
            return null;
        }
    }

    @Override
    public String revision() {
        return revision;
    }

    @Override
    public void sendLegacyTitle(UUID playerId, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) return;
        try {
            send(player, titleTimes.newInstance(fadeIn, stay, fadeOut));
            send(player, titleText.newInstance(subtitleAction, component(subtitle)));
            send(player, titleText.newInstance(titleAction, component(title)));
        } catch (ReflectiveOperationException ignored) {}
    }

    @Override
    public void sendTabHeaderFooter(UUID playerId, String header, String footer) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) return;
        try {
            Object packet = tabPacket.newInstance();
            tabHeader.set(packet, component(header));
            tabFooter.set(packet, component(footer));
            send(player, packet);
        } catch (ReflectiveOperationException ignored) {}
    }

    private Object component(String text) throws ReflectiveOperationException {
        return serialize.invoke(null, "{\"text\":\"" + escape(text == null ? "" : text) + "\"}");
    }

    private static void send(Player player, Object packet) throws ReflectiveOperationException {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object connection = handle.getClass().getField("playerConnection").get(handle);
        for (Method method : connection.getClass().getMethods()) {
            if (!"sendPacket".equals(method.getName()) || method.getParameterCount() != 1) continue;
            method.invoke(connection, packet);
            return;
        }
    }

    private static String escape(String raw) {
        return raw.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }
}
