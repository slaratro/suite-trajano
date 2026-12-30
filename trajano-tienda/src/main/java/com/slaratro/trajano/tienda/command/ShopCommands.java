package com.slaratro.trajano.tienda.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.tienda.TrajanoTiendaPlugin;
import com.slaratro.trajano.tienda.model.ShopModels.ShopCategory;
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

public final class ShopCommands implements CommandExecutor, TabCompleter {

    private final TrajanoTiendaPlugin plugin;

    public ShopCommands(TrajanoTiendaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("vender")) {
            if (!(sender instanceof Player player)) return true;
            if (label.equalsIgnoreCase("sellall") || (args.length > 0 && args[0].equalsIgnoreCase("todo"))) {
                plugin.getShopManager().sellAll(player);
            } else if (label.equalsIgnoreCase("sellhand") || (args.length > 0 && args[0].equalsIgnoreCase("mano"))) {
                plugin.getShopManager().sellHand(player);
            } else {
                // /vender (sin argumentos) abre el cofre interactivo que vende al cerrarse
                plugin.getSellChestMenu().open(player);
            }
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("trajano.tienda.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>Sin permisos.</red>"));
                return true;
            }
            plugin.getShopManager().load();
            sender.sendMessage(TextUtil.prefixed("<green>¡shop.yml de TrajanoTienda recargado en caliente (" + plugin.getShopManager().getTotalProducts() + " productos)!</green>"));
            return true;
        }

        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            plugin.getMenu().openCategories(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("buscar") || sub.equals("search") || sub.equals("find") || sub.equals("b")) {
            if (args.length < 2) {
                TextUtil.send(player, "<yellow>Uso: /tienda buscar <nombre> (ej: /tienda buscar diamond)</yellow>");
                return true;
            }
            String query = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            plugin.getMenu().openSearch(player, query, 0);
            return true;
        }

        ShopCategory cat = plugin.getShopManager().getCategory(sub);
        if (cat != null) {
            plugin.getMenu().openCategory(player, cat, 0);
        } else {
            // Si escribió directamente un ítem (ej: /tienda obsidian), lo buscamos automáticamente
            plugin.getMenu().openSearch(player, String.join(" ", args), 0);
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String p = args[0].toLowerCase(Locale.ROOT);
        if (command.getName().equalsIgnoreCase("vender")) {
            return List.of("mano", "todo").stream().filter(s -> s.startsWith(p)).toList();
        }
        List<String> opts = new ArrayList<>(List.of("buscar"));
        for (ShopCategory c : plugin.getShopManager().getCategories()) opts.add(c.id());
        if (sender.hasPermission("trajano.tienda.admin")) opts.add("reload");
        return opts.stream().filter(s -> s.startsWith(p)).toList();
    }
}
