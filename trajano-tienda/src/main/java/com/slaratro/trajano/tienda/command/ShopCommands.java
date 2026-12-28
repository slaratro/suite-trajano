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
            } else {
                plugin.getShopManager().sellHand(player);
            }
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("trajano.tienda.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>Sin permisos.</red>"));
                return true;
            }
            plugin.getShopManager().load();
            sender.sendMessage(TextUtil.prefixed("<green>¡shop.yml de TrajanoTienda recargado en caliente!</green>"));
            return true;
        }

        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            plugin.getMenu().openCategories(player);
            return true;
        }

        ShopCategory cat = plugin.getShopManager().getCategory(args[0]);
        if (cat != null) {
            plugin.getMenu().openCategory(player, cat);
        } else {
            plugin.getMenu().openCategories(player);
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
        List<String> opts = new ArrayList<>();
        for (ShopCategory c : plugin.getShopManager().getCategories()) opts.add(c.id());
        if (sender.hasPermission("trajano.tienda.admin")) opts.add("reload");
        return opts.stream().filter(s -> s.startsWith(p)).toList();
    }
}
