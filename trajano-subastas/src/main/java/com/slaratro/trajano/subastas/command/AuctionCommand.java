package com.slaratro.trajano.subastas.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.subastas.TrajanoSubastasPlugin;
import com.slaratro.trajano.subastas.service.AuctionManager.SortMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class AuctionCommand implements CommandExecutor, TabCompleter {

    private final TrajanoSubastasPlugin plugin;

    public AuctionCommand(TrajanoSubastasPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("trajano.subastas.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>Sin permisos.</red>"));
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage(TextUtil.prefixed("<green>¡Configuración de TrajanoSubastas recargada en caliente!</green>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden usar /ah (o usa /ah reload).");
            return true;
        }

        if (args.length == 0) {
            plugin.getMenu().openBrowse(player, 0, SortMode.NEWEST, "");
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "vender", "sell" -> {
                if (args.length < 2) {
                    TextUtil.send(player, "<yellow>Uso: /ah vender <precio></yellow>");
                    return true;
                }
                try {
                    double price = Double.parseDouble(args[1].replace(",", "."));
                    plugin.getAuctionManager().createListing(player, price);
                } catch (NumberFormatException e) {
                    TextUtil.playError(player);
                    TextUtil.send(player, "<red>Precio inválido. Ejemplo: <white>/ah vender 500</white></red>");
                }
            }
            case "buscar", "search" -> {
                String query = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "";
                plugin.getMenu().openBrowse(player, 0, SortMode.NEWEST, query);
            }
            case "expirados", "expired", "reclamar" -> plugin.getMenu().openPlayerBin(player, true);
            case "mias", "mis", "selling" -> plugin.getMenu().openPlayerBin(player, false);
            default -> TextUtil.send(player, "<yellow>Uso: /ah [vender <precio>|buscar <texto>|mias|expirados]</yellow>");
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        List<String> opts = new ArrayList<>(List.of("vender", "buscar", "mias", "expirados"));
        if (sender.hasPermission("trajano.subastas.admin")) opts.add("reload");
        String p = args[0].toLowerCase(Locale.ROOT);
        return opts.stream().filter(s -> s.startsWith(p)).toList();
    }
}
