package us.iorilabs.bukkit.modules.disguise;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

public record DisguiseType(String id, String name, String skinOwner, String permission, Skin fixedSkin) {
    private static final String FREE = "none";

    static DisguiseType from(ConfigurationSection section) {
        String name = section.getString("NAME", "").trim();
        if (!Disguises.validName(name)) return null;
        String skin = section.getString("SKIN", name).trim();
        String texture = section.getString("TEXTURE", "").trim();
        return new DisguiseType(
            section.getName(),
            name,
            skin.isEmpty() ? name : skin,
            section.getString("PERMISSION", FREE).trim(),
            texture.isEmpty() ? null : new Skin(texture, section.getString("SIGNATURE", "").trim())
        );
    }

    public boolean usableBy(Player player) {
        return (
            permission.isEmpty() ||
            FREE.equalsIgnoreCase(permission) ||
            player.hasPermission(permission) ||
            player.hasPermission("ioricore.admin")
        );
    }
}
