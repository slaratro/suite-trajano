package com.slaratro.trajano.eventos.papi;

import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import com.slaratro.trajano.eventos.model.EventType;
import com.slaratro.trajano.eventos.service.ServerEventManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class EventosPapiExpansion extends PlaceholderExpansion {

    private final TrajanoEventosPlugin plugin;

    public EventosPapiExpansion(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
    }

    @Override public @NotNull String getIdentifier() { return "trajanoeventos"; }
    @Override public @NotNull String getAuthor() { return "slaratro"; }
    @Override public @NotNull String getVersion() { return "2.0.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        return switch (params.toLowerCase()) {
            case "racha" -> player == null ? "0" : String.valueOf(plugin.getStreakService().getDisplayedStreakDay(player.getUniqueId()));
            case "activo" -> {
                EventType ev = plugin.getEventManager().getActiveEvent();
                yield ev == null ? "Ninguno" : ev.getDisplayName();
            }
            case "tiempo" -> {
                EventType ev = plugin.getEventManager().getActiveEvent();
                yield ev == null ? "-" : ServerEventManager.formatClock(plugin.getEventManager().getRemainingSeconds());
            }
            default -> null;
        };
    }
}
