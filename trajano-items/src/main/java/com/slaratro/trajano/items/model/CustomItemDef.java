package com.slaratro.trajano.items.model;

import org.bukkit.Material;

import java.util.List;
import java.util.Locale;

/**
 * Definición de ítems, armas, armaduras y muebles personalizados de TrajanoItems.
 * Cada uno lleva su customModelData listo para asociar modelos 3D de Blockbench en el Resource Pack.
 */
public enum CustomItemDef {
    ESPADA_INFERNAL(
        "espada_infernal", "<gradient:#ef4444:#f97316><bold>🔥 Espada Infernal</bold></gradient>",
        Material.NETHERITE_SWORD, 1001, Category.WEAPON,
        List.of(
            "<gray>Forjada en las profundidades del Nether.</gray>",
            "",
            "<gold><bold>Habilidad (Click Der / Golpe):</bold></gold>",
            "<white>Enciende enemigos y bloques cercanos con una ola de fuego.</white>",
            "<dark_gray>Cooldown: 4s | Crafteable en mesa</dark_gray>"
        )
    ),
    MARTILLO_THOR(
        "martillo_thor", "<gradient:#38bdf8:#818cf8><bold>⚡ Martillo de Thor</bold></gradient>",
        Material.DIAMOND_AXE, 1002, Category.WEAPON,
        List.of(
            "<gray>Canaliza la furia de la tormenta.</gray>",
            "",
            "<aqua><bold>Habilidad (Click Derecho):</bold></aqua>",
            "<white>Invoca un rayo donde miras con daño en área.</white>",
            "<dark_gray>Cooldown: 6s | Crafteable en mesa</dark_gray>"
        )
    ),
    BASTON_ENDER(
        "baston_ender", "<gradient:#a855f7:#ec4899><bold>✦ Bastón del End</bold></gradient>",
        Material.BLAZE_ROD, 1003, Category.WEAPON,
        List.of(
            "<gray>Reliquia dimensional de los Enderman.</gray>",
            "",
            "<light_purple><bold>Habilidad (Click Derecho):</bold></light_purple>",
            "<white>Teletranspórtate 10 bloques hacia donde miras.</white>",
            "<dark_gray>Cooldown: 3s | Crafteable en mesa</dark_gray>"
        )
    ),
    BOTAS_VIENTO(
        "botas_viento", "<gradient:#22d3ee:#34d399><bold>💨 Botas del Viento</bold></gradient>",
        Material.DIAMOND_BOOTS, 2001, Category.ARMOR,
        List.of(
            "<gray>Ligeras como una pluma.</gray>",
            "",
            "<green><bold>Pasiva (Al equipar):</bold></green>",
            "<white>Velocidad II + Salto I + estela de viento.</white>",
            "<dark_gray>Crafteable en mesa</dark_gray>"
        )
    ),
    CASCO_MINERO(
        "casco_minero", "<gradient:#fbbf24:#fde047><bold>⛏ Casco del Minero</bold></gradient>",
        Material.GOLDEN_HELMET, 2002, Category.ARMOR,
        List.of(
            "<gray>Con linterna integrada para cuevas profundas.</gray>",
            "",
            "<yellow><bold>Pasiva (Al equipar):</bold></yellow>",
            "<white>Visión Nocturna permanente + Prisa Minera I.</white>",
            "<dark_gray>Crafteable en mesa</dark_gray>"
        )
    ),
    SILLON_REAL(
        "sillon_real", "<gold><bold>🛋 Sillón Real</bold></gold>",
        Material.CRIMSON_STAIRS, 3001, Category.FURNITURE,
        List.of(
            "<gray>Mueble 3D decorativo de Trajano.</gray>",
            "<yellow>▶ Click Derecho al colocar:</yellow> <white>Siéntate cómodamente</white>",
            "<red>▶ Shift + Click Derecho:</red> <white>Recoger mueble</white>"
        )
    ),
    MESA_ROBLE(
        "mesa_roble", "<gold><bold>🪵 Mesa de Roble</bold></gold>",
        Material.DARK_OAK_SLAB, 3002, Category.FURNITURE,
        List.of(
            "<gray>Mueble 3D decorativo para tu casa.</gray>",
            "<red>▶ Shift + Click Derecho:</red> <white>Recoger mueble</white>"
        )
    ),
    LAMPARA_MAGICA(
        "lampara_magica", "<aqua><bold>🏮 Lámpara Mágica</bold></aqua>",
        Material.SOUL_LANTERN, 3003, Category.FURNITURE,
        List.of(
            "<gray>Mueble 3D interactivo con aura mágica.</gray>",
            "<yellow>▶ Click Derecho:</yellow> <white>Encender / Apagar luz</white>",
            "<red>▶ Shift + Click Derecho:</red> <white>Recoger mueble</white>"
        )
    ),
    COFRE_TESORO(
        "cofre_tesoro", "<gradient:#fbbf24:#f59e0b><bold>📦 Baúl del Tesoro</bold></gradient>",
        Material.CHEST, 3004, Category.FURNITURE,
        List.of(
            "<gray>Mueble 3D que abre tu Cofre del End privado.</gray>",
            "<yellow>▶ Click Derecho:</yellow> <white>Abrir almacenamiento</white>",
            "<red>▶ Shift + Click Derecho:</red> <white>Recoger mueble</white>"
        )
    );

    public enum Category { WEAPON, ARMOR, FURNITURE }

    private final String id;
    private final String displayName;
    private final Material baseMaterial;
    private final int customModelData;
    private final Category category;
    private final List<String> lore;

    CustomItemDef(String id, String displayName, Material baseMaterial, int customModelData, Category category, List<String> lore) {
        this.id = id;
        this.displayName = displayName;
        this.baseMaterial = baseMaterial;
        this.customModelData = customModelData;
        this.category = category;
        this.lore = lore;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public Material getBaseMaterial() { return baseMaterial; }
    public int getCustomModelData() { return customModelData; }
    public Category getCategory() { return category; }
    public List<String> getLore() { return lore; }

    public static CustomItemDef fromId(String id) {
        if (id == null) return null;
        String clean = id.trim().toLowerCase(Locale.ROOT);
        for (CustomItemDef d : values()) {
            if (d.id.equals(clean)) return d;
        }
        return null;
    }
}
