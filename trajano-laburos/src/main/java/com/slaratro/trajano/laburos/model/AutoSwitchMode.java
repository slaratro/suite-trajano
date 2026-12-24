package com.slaratro.trajano.laburos.model;

public enum AutoSwitchMode {
    OFF("Desactivado", "<red>OFF</red>", "No cambia ni sugiere trabajos automáticamente"),
    SUGGEST("Sugerencia 1-Click", "<yellow>SUGERIR</yellow>", "Muestra un botón clickeable en chat si haces otra actividad"),
    AUTO("Cambio Automático", "<green>AUTO</green>", "Cambia de trabajo automáticamente al picar, talar, pescar o cazar");

    private final String label;
    private final String styled;
    private final String description;

    AutoSwitchMode(String label, String styled, String description) {
        this.label = label;
        this.styled = styled;
        this.description = description;
    }

    public String getLabel() { return label; }
    public String getStyled() { return styled; }
    public String getDescription() { return description; }

    public AutoSwitchMode next() {
        return switch (this) {
            case OFF -> SUGGEST;
            case SUGGEST -> AUTO;
            case AUTO -> OFF;
        };
    }
}
