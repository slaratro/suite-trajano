package com.slaratro.trajano.eventos.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import com.slaratro.trajano.eventos.model.EventType;
import com.slaratro.trajano.eventos.service.ServerEventManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EventoCommand implements CommandExecutor, TabCompleter {

    private final TrajanoEventosPlugin plugin;

    public EventoCommand(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            EventType active = plugin.getEventManager().getActiveEvent();
            if (active == null) {
                int interval = plugin.getConfig().getInt("scheduler.interval-minutes", 90);
                sender.sendMessage(TextUtil.prefixed("<gray>No hay ningún evento activo ahora. Los eventos automáticos ocurren cada <white>" + interval + " min</white>.</gray>"));
            } else {
                String time = ServerEventManager.formatClock(plugin.getEventManager().getRemainingSeconds());
                sender.sendMessage(TextUtil.prefixed("<gray>Evento activo:</gray> " + active.getStyledTitle() + " <dark_gray>(</dark_gray><white>" + time + "</white><dark_gray>)</dark_gray>"));
            }
            return true;
        }

        if (!sender.hasPermission("trajano.eventos.admin")) {
            sender.sendMessage(TextUtil.prefixed("<red>No tienes permisos de administrador.</red>"));
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getEventManager().startScheduler();
                sender.sendMessage(TextUtil.prefixed("<green>¡Configuración de TrajanoEventos recargada en caliente!</green>"));
            }
            case "detener", "stop" -> {
                if (plugin.getEventManager().getActiveEvent() == null) {
                    sender.sendMessage(TextUtil.prefixed("<yellow>No hay ningún evento activo.</yellow>"));
                } else {
                    plugin.getEventManager().stopActiveEvent(false);
                    sender.sendMessage(TextUtil.prefixed("<green>Evento detenido correctamente.</green>"));
                }
            }
            case "iniciar", "start" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /evento iniciar <fiebre_oro|torneo_pesca|supply_drop|lluvia_xp></yellow>"));
                    return true;
                }
                EventType type = EventType.fromInput(args[1]);
                if (type == null) {
                    sender.sendMessage(TextUtil.prefixed("<red>Evento desconocido. Opciones: fiebre_oro, torneo_pesca, supply_drop, lluvia_xp.</red>"));
                    return true;
                }
                if (plugin.getEventManager().startEvent(type)) {
                    sender.sendMessage(TextUtil.prefixed("<green>Evento iniciado:</green> " + type.getStyledTitle()));
                } else {
                    sender.sendMessage(TextUtil.prefixed("<red>No se pudo iniciar el evento (revisa el mundo configurado).</red>"));
                }
            }
            default -> sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /evento [iniciar|detener|reload]</yellow>"));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("trajano.eventos.admin")) return List.of();
        if (args.length == 1) {
            return List.of("iniciar", "detener", "reload").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("iniciar")) {
            List<String> types = new ArrayList<>();
            for (EventType t : EventType.values()) types.add(t.getId());
            return types.stream().filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}
