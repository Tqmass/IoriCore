package us.iorilabs.bukkit.modules.disguise;

// ~ rank: nombre del rango con el que se le ve, o vacío si se le ve con el suyo.
public record Disguise(String name, String skinOwner, Skin skin, String rank) {}
