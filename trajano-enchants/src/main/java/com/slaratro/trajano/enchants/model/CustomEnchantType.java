package com.slaratro.trajano.enchants.model;

import org.bukkit.Material;
import org.bukkit.Tag;

import java.util.Locale;

public enum CustomEnchantType {
    DESHOJADOR(
        "deshojador",
        "Deshojador",
        3,
        Material.OAK_LEAVES,
        "<green>",
        "Azadas",
        "Arranca en cascada todas las hojas naturales del árbol de una sola vez."
    ),
    TALADOR(
        "talador",
        "Talador",
        3,
        Material.IRON_AXE,
        "<gold>",
        "Hachas",
        "Tala el árbol completo de golpe (Nivel III replanta el brote automáticamente)."
    ),
    FUNDICION(
        "fundicion",
        "Fundición",
        1,
        Material.BLAST_FURNACE,
        "<#fb923c>",
        "Picos",
        "Auto-cocina minerales, piedra y arena al picarlos (compatible con Fortuna)."
    ),
    IMAN(
        "iman",
        "Imán",
        1,
        Material.ENDER_EYE,
        "<aqua>",
        "Herramientas y Armas",
        "Teletransporta los drops de bloques y enemigos directo a tu inventario."
    ),
    COSECHADOR(
        "cosechador",
        "Cosechador",
        2,
        Material.WHEAT,
        "<yellow>",
        "Azadas",
        "Cosecha cultivos maduros en área 3x3 (Nv.I) o 5x5 (Nv.II) y replanta solo."
    ),
    VETA(
        "veta",
        "Veta",
        2,
        Material.DIAMOND_ORE,
        "<light_purple>",
        "Picos",
        "Mina venas enteras de minerales conectados al picar un solo bloque."
    );

    private final String id;
    private final String displayName;
    private final int maxLevel;
    private final Material icon;
    private final String colorTag;
    private final String targetLabel;
    private final String description;

    CustomEnchantType(String id, String displayName, int maxLevel, Material icon, String colorTag, String targetLabel, String description) {
        this.id = id;
        this.displayName = displayName;
        this.maxLevel = maxLevel;
        this.icon = icon;
        this.colorTag = colorTag;
        this.targetLabel = targetLabel;
        this.description = description;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public int getMaxLevel() { return maxLevel; }
    public Material getIcon() { return icon; }
    public String getColorTag() { return colorTag; }
    public String getTargetLabel() { return targetLabel; }
    public String getDescription() { return description; }

    public boolean canApplyTo(Material mat) {
        if (mat == null || mat == Material.AIR) return false;
        return switch (this) {
            case DESHOJADOR, COSECHADOR -> Tag.ITEMS_HOES.isTagged(mat);
            case TALADOR -> Tag.ITEMS_AXES.isTagged(mat);
            case FUNDICION, VETA -> Tag.ITEMS_PICKAXES.isTagged(mat);
            case IMAN -> Tag.ITEMS_PICKAXES.isTagged(mat)
                || Tag.ITEMS_AXES.isTagged(mat)
                || Tag.ITEMS_SHOVELS.isTagged(mat)
                || Tag.ITEMS_HOES.isTagged(mat)
                || Tag.ITEMS_SWORDS.isTagged(mat)
                || mat == Material.BOW
                || mat == Material.CROSSBOW
                || mat == Material.TRIDENT
                || mat == Material.MACE;
        };
    }

    public static CustomEnchantType fromInput(String input) {
        if (input == null) return null;
        String clean = input.trim().toLowerCase(Locale.ROOT)
            .replace("ó", "o").replace("á", "a").replace("í", "i");
        for (CustomEnchantType t : values()) {
            if (t.id.equals(clean) || t.name().equalsIgnoreCase(clean)) {
                return t;
            }
        }
        return null;
    }
}
