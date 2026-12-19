package us.iorilabs.bukkit.modules.disguise;

public record Skin(String value, String signature) {
    public boolean valid() {
        return value != null && !value.isEmpty();
    }
}
