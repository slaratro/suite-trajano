package com.slaratro.trajano.enchants.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.enchants.TrajanoEnchantsPlugin;
import com.slaratro.trajano.enchants.model.CustomEnchantType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EnchantCommand implements CommandExecutor, TabCompleter {

    private final TrajanoEnchantsPlugin plugin;

    public EnchantCommand(TrajanoEnchantsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("tienda")) {
            if (sender instanceof Player player) {
                plugin.getShopMenu().open(player);
            } else {
                sender.sendMessage("Usa /tenchant dar <jugador> <encantamiento> [nivel] o /tenchant reload");
            }
            return true;
        }

        if (!sender.hasPermission("trajano.enchants.admin")) {
            sender.sendMessage(TextUtil.prefixed("<red>No tienes permisos de administrador.</red>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage(TextUtil.prefixed("<green>¡Configuración de TrajanoEnchants recargada en caliente!</green>"));
            }
            case "dar" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /tenchant dar <jugador> <encantamiento> [nivel]</yellow>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                CustomEnchantType type = CustomEnchantType.fromInput(args[2]);
                if (target == null || type == null) {
                    sender.sendMessage(TextUtil.prefixed("<red>Jugador o encantamiento inválido.</red>"));
                    return true;
                }
                int level = args.length >= 4 ? parseLevel(args[3], 1) : 1;
                target.getInventory().addItem(plugin.getEnchantManager().createBook(type, level));
                sender.sendMessage(TextUtil.prefixed("<green>Libro entregado a <white>" + target.getName() + "</white>: " + type.getDisplayName() + " " + TextUtil.toRoman(level) + "</green>"));
            }
            case "aplicar" -> {
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    TextUtil.send(player, "<yellow>Uso: /tenchant aplicar <encantamiento> [nivel]</yellow>");
                    return true;
                }
                CustomEnchantType type = CustomEnchantType.fromInput(args[1]);
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (type == null || hand.getType() == Material.AIR) {
                    TextUtil.send(player, "<red>Encantamiento inválido o no tienes una herramienta en la mano.</red>");
                    return true;
                }
                int level = args.length >= 3 ? parseLevel(args[2], 1) : 1;
                plugin.getEnchantManager().applyEnchant(hand, type, level);
                TextUtil.playLevelUp(player);
                TextUtil.send(player, "<green>Aplicado</green> " + type.getColorTag() + type.getDisplayName() + " " + TextUtil.toRoman(level) + " <green>a tu herramienta!</green>");
            }
            default -> sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /tenchant [tienda|dar|aplicar|reload]</yellow>"));
        }
        return true;
    }

    private int parseLevel(String raw, int def) {
        try {
            return Math.max(1, Integer.parseInt(raw));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<>(List.of("tienda"));
            if (sender.hasPermission("trajano.enchants.admin")) {
                opts.addAll(List.of("dar", "aplicar", "reload"));
            }
            return opts.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("dar")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if ((args.length == 2 && args[0].equalsIgnoreCase("aplicar"))
            || (args.length == 3 && args[0].equalsIgnoreCase("dar"))) {
            String p = args[args.length - 1].toLowerCase(Locale.ROOT);
            List<String> names = new ArrayList<>();
            for (CustomEnchantType t : CustomEnchantType.values()) names.add(t.getId());
            return names.stream().filter(s -> s.startsWith(p)).toList();
        }
        return List.of();
    }
}
