package com.slaratro.trajano.generador.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.generador.TrajanoGeneradorPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class GeneratorCommand implements CommandExecutor, TabCompleter {

    private final TrajanoGeneradorPlugin plugin;

    public GeneratorCommand(TrajanoGeneradorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0) {
            if (!sender.hasPermission("trajano.generador.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>Sin permisos.</red>"));
                return true;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "reload" -> {
                    plugin.reloadConfig();
                    plugin.getTableService().load();
                    sender.sendMessage(TextUtil.prefixed("<green>¡Probabilidades de TrajanoGenerador recargadas en caliente!</green>"));
                    return true;
                }
                case "toggle" -> {
                    boolean next = !plugin.isGeneratorEnabled();
                    plugin.setGeneratorEnabled(next);
                    sender.sendMessage(TextUtil.prefixed("<gray>Generador de minerales:</gray> " + (next ? "<green><bold>ACTIVADO</bold></green>" : "<red><bold>DESACTIVADO</bold></red>")));
                    return true;
                }
                default -> {
                    sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /generador [reload|toggle]</yellow>"));
                    return true;
                }
            }
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Usa /generador reload o /generador toggle desde consola.");
            return true;
        }
        plugin.getMenu().open(player);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1 && sender.hasPermission("trajano.generador.admin")) {
            String p = args[0].toLowerCase(Locale.ROOT);
            return List.of("reload", "toggle").stream().filter(s -> s.startsWith(p)).toList();
        }
        return List.of();
    }
}
