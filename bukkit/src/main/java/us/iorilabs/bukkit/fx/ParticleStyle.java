package us.iorilabs.bukkit.fx;

import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public enum ParticleStyle {
    SMOKE("LARGE_SMOKE", "LARGE_SMOKE", "SMOKE_LARGE"),
    HEART("HEART", "HEART"),
    ENCHANT("FLYING_GLYPH", "ENCHANT", "ENCHANTMENT_TABLE"),
    PORTAL("PORTAL", "PORTAL"),
    NOTE("NOTE", "NOTE"),
    CLOUD("CLOUD", "CLOUD"),
    RAIN("WATERDRIP", "DRIPPING_WATER", "DRIP_WATER"),
    SPARK("FIREWORKS_SPARK", "FIREWORK", "FIREWORKS_SPARK"),
    FLAME("FLAME", "FLAME"),
    DRAGON("WITCH_MAGIC", "DRAGON_BREATH", "WITCH", "SPELL_WITCH"),
    TOTEM("HAPPY_VILLAGER", "TOTEM_OF_UNDYING", "TOTEM", "HAPPY_VILLAGER", "VILLAGER_HAPPY"),
    SNOW("SNOW_SHOVEL", "SNOWFLAKE", "ITEM_SNOWBALL", "SNOW_SHOVEL"),
    PETAL("HEART", "CHERRY_LEAVES"),
    GLOW("FIREWORKS_SPARK", "END_ROD");

    private final String legacy;
    private final String[] modern;

    ParticleStyle(String legacy, String... modern) {
        this.legacy = legacy;
        this.modern = modern;
    }
}
