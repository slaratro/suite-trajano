package com.slaratro.trajano.laburos.model;

import org.bukkit.Material;

import java.util.Locale;

public enum TipoTrabajo {
    MINERO("minero", "Minero", Material.DIAMOND_PICKAXE, "<aqua>", "Gana dinero picando piedra y minerales"),
    LENADOR("lenador", "Leñador", Material.IRON_AXE, "<green>", "Gana dinero talando árboles y bosques"),
    EXCAVADOR("excavador", "Excavador", Material.GOLDEN_SHOVEL, "<yellow>", "Gana dinero excavando tierra, arena y grava"),
    CONSTRUCTOR("constructor", "Constructor", Material.BRICKS, "<gold>", "Gana dinero construyendo y colocando bloques"),
    PESCADOR("pescador", "Pescador", Material.FISHING_ROD, "<blue>", "Gana dinero pescando + más peces raros y míticos"),
    CAZADOR("cazador", "Cazador", Material.BOW, "<red>", "Gana dinero cazando mobs y jefes"),
    ENCANTADOR("encantador", "Encantador", Material.ENCHANTING_TABLE, "<light_purple>", "Gana dinero encantando equipamiento"),
    CRAFTEADOR("crafteador", "Crafteador", Material.CRAFTING_TABLE, "<#f59e0b>", "Gana dinero fabricando objetos"),
    HERRERO("herrero", "Herrero", Material.ANVIL, "<gray>", "Gana dinero forjando y reparando en el yunque"),
    ASESINO("asesino", "Asesino", Material.WITHER_SKELETON_SKULL, "<dark_red>", "Gana dinero en PvP eliminando jugadores"),
    DESEMPLEADO("desempleado", "Sin Trabajo", Material.BARRIER, "<dark_gray>", "Renuncia a tu trabajo activo (conservas tu nivel)");

    private final String id;
    private final String nombre;
    private final Material material;
    private final String colorTag;
    private final String descripcion;

    TipoTrabajo(String id, String nombre, Material material, String colorTag, String descripcion) {
        this.id = id;
        this.nombre = nombre;
        this.material = material;
        this.colorTag = colorTag;
        this.descripcion = descripcion;
    }

    public String getId() { return id; }
    public String getNombre() { return nombre; }
    public Material getMaterial() { return material; }
    public String getColorTag() { return colorTag; }
    public String getDescripcion() { return descripcion; }

    public String getStyledName() {
        return colorTag + nombre;
    }

    public static TipoTrabajo fromInput(String input) {
        if (input == null) return null;
        String clean = input.trim().toLowerCase(Locale.ROOT)
            .replace("ñ", "n")
            .replace("á", "a")
            .replace("é", "e")
            .replace("í", "i")
            .replace("ó", "o")
            .replace("ú", "u");

        for (TipoTrabajo t : values()) {
            if (t.id.equals(clean) || t.name().equalsIgnoreCase(clean)) {
                return t;
            }
        }
        // Prefix match para cambio aún más rápido (ej: /l min -> MINERO)
        for (TipoTrabajo t : values()) {
            if (t.id.startsWith(clean) && clean.length() >= 2) {
                return t;
            }
        }
        return null;
    }
}
