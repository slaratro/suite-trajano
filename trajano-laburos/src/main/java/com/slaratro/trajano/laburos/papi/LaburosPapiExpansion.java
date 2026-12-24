package com.slaratro.trajano.laburos.papi;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.PlayerJobProfile;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Mantiene el identificador "mislaburos" para compatibilidad total con TAB y Scoreboards.
 * Placeholders:
 *  - %mislaburos_trabajo%
 *  - %mislaburos_nivel%
 *  - %mislaburos_nivel_global%
 *  - %mislaburos_prestigio%
 *  - %mislaburos_racha%
 *  - %mislaburos_misiones%
 *  - %mislaburos_modo%
 */
public final class LaburosPapiExpansion extends PlaceholderExpansion {

    private final TrajanoLaburosPlugin plugin;

    public LaburosPapiExpansion(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "mislaburos";
    }

    @Override
    public @NotNull String getAuthor() {
        return "slaratro";
    }

    @Override
    public @NotNull String getVersion() {
        return "2.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        PlayerJobProfile profile = plugin.getJobManager().getProfile(player.getUniqueId());
        TipoTrabajo active = profile.getActiveJob();

        return switch (params.toLowerCase()) {
            case "trabajo" -> active.getNombre();
            case "nivel" -> active == TipoTrabajo.DESEMPLEADO ? "0" : String.valueOf(profile.getJobLevel(active));
            case "nivel_global" -> String.valueOf(profile.getGlobalLevel());
            case "prestigio" -> profile.getPrestige() == 0 ? "-" : TextUtil.toRoman(profile.getPrestige());
            case "racha" -> String.format("x%.2f", plugin.getComboService().getMultiplier(player.getUniqueId()));
            case "misiones" -> plugin.getContractService().countCompleted(player.getUniqueId()) + "/3";
            case "modo" -> profile.getAutoSwitchMode().getLabel();
            default -> null;
        };
    }
}
