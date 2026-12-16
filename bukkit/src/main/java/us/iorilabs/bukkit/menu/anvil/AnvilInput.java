package us.iorilabs.bukkit.menu.anvil;

import java.util.function.Consumer;
import org.bukkit.entity.Player;
import us.iorilabs.abstraction.VersionWrapper;
import us.iorilabs.bukkit.IoriCorePlugin;

public final class AnvilInput {

    private static volatile boolean broken;

    private AnvilInput() {}

    public static boolean open(
        IoriCorePlugin plugin,
        Player player,
        String title,
        String initial,
        Consumer<String> onComplete,
        Runnable onCancel
    ) {
        if (plugin == null || player == null || onComplete == null) return false;

        VersionWrapper wrapper = plugin.abstraction();
        String safeTitle = title == null ? "" : title;
        if (wrapper == null || broken || !wrapper.supportsAnvilInput()) {
            ChatInput.open(plugin, player, safeTitle, onComplete, onCancel);
            return true;
        }

        try {
            wrapper.openAnvilInput(
                player.getUniqueId(),
                safeTitle,
                initial == null ? "" : initial,
                onComplete,
                onCancel
            );
        } catch (LinkageError | RuntimeException ex) {
            broken = true;
            plugin.getLogger().info("Anvil input is not available on this version · using chat instead");
            ChatInput.open(plugin, player, safeTitle, onComplete, onCancel);
        }
        return true;
    }

    public static void close(IoriCorePlugin plugin, Player player) {
        if (plugin == null || player == null) return;
        ChatInput.close(player);
        VersionWrapper wrapper = plugin.abstraction();
        if (wrapper != null && !broken) wrapper.closeAnvilInput(player.getUniqueId());
    }
}
