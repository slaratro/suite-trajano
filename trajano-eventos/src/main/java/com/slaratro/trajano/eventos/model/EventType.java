package com.slaratro.trajano.eventos.model;

import net.kyori.adventure.bossbar.BossBar;

import java.util.Locale;

public enum EventType {
    FIEBRE_ORO("fiebre_oro", "Fiebre del Oro", "<gold><bold>⛏ FIEBRE DEL ORO</bold></gold>", BossBar.Color.YELLOW,
        "¡Cada mineral y piedra natural que piques da dinero extra y pepitas de oro!"),
    TORNEO_PESCA("torneo_pesca", "Torneo de Pesca", "<aqua><bold>🎣 TORNEO DE PESCA</bold></aqua>", BossBar.Color.BLUE,
        "¡Atrapa el pez más pesado antes de que termine el tiempo! Premios Top 1-3 + Libro Custom."),
    SUPPLY_DROP("supply_drop", "Suministros Aéreos", "<red><bold>📦 SUMINISTROS AÉREOS</bold></red>", BossBar.Color.RED,
        "¡Cayó un cofre con botín épico y un Libro Encantado! Sé el primero en abrirlo."),
    LLUVIA_XP("lluvia_xp", "Lluvia de XP", "<light_purple><bold>✨ LLUVIA DE XP x2</bold></light_purple>", BossBar.Color.PURPLE,
        "¡Experiencia doble al minar minerales y derrotar mobs!");

    private final String id;
    private final String displayName;
    private final String styledTitle;
    private final BossBar.Color barColor;
    private final String announcement;

    EventType(String id, String displayName, String styledTitle, BossBar.Color barColor, String announcement) {
        this.id = id;
        this.displayName = displayName;
        this.styledTitle = styledTitle;
        this.barColor = barColor;
        this.announcement = announcement;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getStyledTitle() { return styledTitle; }
    public BossBar.Color getBarColor() { return barColor; }
    public String getAnnouncement() { return announcement; }

    public static EventType fromInput(String raw) {
        if (raw == null) return null;
        String clean = raw.trim().toLowerCase(Locale.ROOT).replace("-", "_");
        for (EventType t : values()) {
            if (t.id.equals(clean) || t.name().equalsIgnoreCase(clean)) return t;
        }
        return null;
    }
}
