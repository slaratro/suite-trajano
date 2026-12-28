package com.slaratro.trajano.eventos.command;

import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class DiarioCommand implements CommandExecutor {

    private final TrajanoEventosPlugin plugin;

    public DiarioCommand(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden abrir /diario.");
            return true;
        }
        plugin.getStreakMenu().open(player);
        return true;
    }
}
