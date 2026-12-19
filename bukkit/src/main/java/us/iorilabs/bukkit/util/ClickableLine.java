package us.iorilabs.bukkit.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

public final class ClickableLine {

    private ClickableLine() {}

    // ~ Envía la línea haciendo clicable solo el trozo "button". Si no aparece, la línea va como texto normal.
    // ~ Toda la línea abre el enlace al pulsarla.
    public static void sendUrl(Player viewer, String line, String url, String hover) {
        BaseComponent[] parts = TextComponent.fromLegacyText(line);
        ClickEvent click = new ClickEvent(ClickEvent.Action.OPEN_URL, url);
        HoverEvent tooltip = new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(hover));
        for (BaseComponent part : parts) {
            part.setClickEvent(click);
            part.setHoverEvent(tooltip);
        }
        try {
            viewer.spigot().sendMessage(parts);
        } catch (NoSuchMethodError | UnsupportedOperationException ex) {
            viewer.sendMessage(line);
        }
    }

    public static void send(Player viewer, String line, String button, String command, String hover) {
        int at = button == null || button.isEmpty() ? -1 : line.indexOf(button);
        if (at < 0) {
            viewer.sendMessage(line);
            return;
        }

        BaseComponent[] clickable = TextComponent.fromLegacyText(button);
        ClickEvent click = new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
        HoverEvent tooltip = new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(hover));
        for (BaseComponent part : clickable) {
            part.setClickEvent(click);
            part.setHoverEvent(tooltip);
        }

        List<BaseComponent> parts = new ArrayList<>(Arrays.asList(TextComponent.fromLegacyText(line.substring(0, at))));
        parts.addAll(Arrays.asList(clickable));
        parts.addAll(Arrays.asList(TextComponent.fromLegacyText(line.substring(at + button.length()))));
        try {
            viewer.spigot().sendMessage(parts.toArray(new BaseComponent[0]));
        } catch (NoSuchMethodError | UnsupportedOperationException ex) {
            viewer.sendMessage(line);
        }
    }
}
