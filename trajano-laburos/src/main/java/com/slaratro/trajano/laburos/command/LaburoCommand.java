package com.slaratro.trajano.laburos.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.PlayerJobProfile;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class LaburoCommand implements CommandExecutor, TabCompleter {

    private final TrajanoLaburosPlugin plugin;

    public LaburoCommand(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("trajano.laburos.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>No tienes permisos para recargar.</red>"));
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage(TextUtil.prefixed("<green>¡Configuración de TrajanoLaburos recargada en caliente sin reiniciar!</green>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede ser usado por jugadores (o usa /laburo reload).");
            return true;
        }

        if (args.length == 0) {
            plugin.getMenu().openMain(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "volver", "back", "anterior" -> plugin.getJobManager().swapPreviousJob(player);
            case "auto", "rapido" -> plugin.getJobManager().cycleAutoSwitch(player);
            case "misiones", "contratos", "daily" -> plugin.getMenu().openContracts(player);
            case "prestigio", "prestige" -> plugin.getJobManager().tryPrestige(player);
            case "perfil", "stats" -> sendProfile(player);
            case "top", "ranking" -> sendTop(player);
            default -> {
                TipoTrabajo job = TipoTrabajo.fromInput(sub);
                if (job != null) {
                    plugin.getJobManager().setJob(player, job, false);
                } else {
                    TextUtil.playError(player);
                    TextUtil.send(player, "<red>Trabajo o subcomando desconocido.</red> <gray>Usa <white>/l</white>, <white>/l <oficio></white>, <white>/l volver</white>, <white>/l auto</white> o <white>/l misiones</white>.</gray>");
                }
            }
        }
        return true;
    }

    private void sendProfile(Player player) {
        PlayerJobProfile p = plugin.getJobManager().getProfile(player.getUniqueId());
        double reqGlobal = PlayerJobProfile.requiredGlobalXp(p.getGlobalLevel());
        TextUtil.send(player, "<gold><bold>--- Tu Perfil Trajano ---</bold></gold>");
        player.sendMessage(TextUtil.parse(" <gray>Trabajo activo:</gray> " + p.getActiveJob().getStyledName() + " <dark_gray>(Nv." + p.getJobLevel(p.getActiveJob()) + ")</dark_gray>"));
        player.sendMessage(TextUtil.parse(" <gray>Modo rápido:</gray> " + p.getAutoSwitchMode().getStyled()));
        player.sendMessage(TextUtil.parse(" <gray>Nivel Global:</gray> <yellow>" + p.getGlobalLevel() + "</yellow> " + TextUtil.progressBar(p.getGlobalXp(), reqGlobal, 12)));
        player.sendMessage(TextUtil.parse(" <gray>Prestigio:</gray> <light_purple>" + (p.getPrestige() == 0 ? "0" : TextUtil.toRoman(p.getPrestige())) + "</light_purple> <dark_gray>|</dark_gray> <gray>Total ganado:</gray> <green>$" + TextUtil.formatMoney(p.getTotalEarned()) + "</green>"));
    }

    private void sendTop(Player player) {
        TextUtil.send(player, "<gold><bold>🏆 Top Niveles Globales de Trajano</bold></gold>");
        Map<UUID, Integer> top = plugin.getDatabase().getTopGlobalLevels(10);
        int pos = 1;
        for (Map.Entry<UUID, Integer> entry : top.entrySet()) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(entry.getKey());
            String name = op.getName() != null ? op.getName() : entry.getKey().toString().substring(0, 8);
            player.sendMessage(TextUtil.parse(" <yellow>#" + pos++ + "</yellow> <white>" + name + "</white> <dark_gray>—</dark_gray> <aqua>Nivel " + entry.getValue() + "</aqua>"));
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>(List.of("volver", "auto", "misiones", "perfil", "top", "prestigio"));
        if (sender.hasPermission("trajano.laburos.admin")) {
            options.add("reload");
        }
        for (TipoTrabajo t : TipoTrabajo.values()) {
            options.add(t.getId());
        }
        return options.stream().filter(s -> s.startsWith(prefix)).toList();
    }
}
