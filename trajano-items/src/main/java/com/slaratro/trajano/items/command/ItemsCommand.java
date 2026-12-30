package com.slaratro.trajano.items.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;
import com.slaratro.trajano.items.service.ResourcePackBuilder.BuildResult;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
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

public final class ItemsCommand implements CommandExecutor, TabCompleter {

    private final TrajanoItemsPlugin plugin;

    public ItemsCommand(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (label.equalsIgnoreCase("emojis")
            || (args.length > 0 && (args[0].equalsIgnoreCase("emojis") || args[0].equalsIgnoreCase("emoji")))) {
            sender.sendMessage(TextUtil.prefixed("<yellow><bold>Emojis disponibles en el chat:</bold></yellow>"));
            Component line = Component.empty();
            for (Map.Entry<String, Component> e : plugin.getEmojiListener().getEmojis().entrySet()) {
                line = line.append(TextUtil.parse("<gray>" + e.getKey() + "</gray> "))
                    .append(e.getValue())
                    .append(TextUtil.parse("  "));
            }
            sender.sendMessage(line);
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("pack")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Este subcomando solo puede usarse dentro del juego.");
                return true;
            }
            plugin.getEmojiListener().upgradeInventoryItems(player);
            if (plugin.getEmojiListener().sendPack(player)) {
                sender.sendMessage(TextUtil.prefixed("<aqua>Enviando Resource Pack oficial de Trajano...</aqua>"));
            } else {
                sender.sendMessage(TextUtil.prefixed("<red>El Resource Pack no está habilitado o no tiene URL configurada en config.yml.</red>"));
            }
            return true;
        }

        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.getEmojiListener().upgradeInventoryItems(player);
                plugin.getCatalogMenu().open(player);
            } else {
                sender.sendMessage("Usa /titems dar <jugador> <id>, /titems buildpack o /titems reload");
            }
            return true;
        }

        if (!sender.hasPermission("trajano.items.admin")) {
            sender.sendMessage(TextUtil.prefixed("<red>No tienes permisos de administrador.</red>"));
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getEmojiListener().reloadEmojis();
                sender.sendMessage(TextUtil.prefixed("<green>¡TrajanoItems recargado en caliente!</green>"));
            }
            case "buildpack" -> {
                try {
                    BuildResult res = plugin.getPackBuilder().buildZip();
                    plugin.getConfig().set("resource-pack.sha1", res.sha1Hex());
                    plugin.saveConfig();
                    sender.sendMessage(TextUtil.prefixed("<green>Resource Pack compilado: <white>TrajanoPack.zip</white> (" + res.fileCount() + " archivos)</green>"));
                    sender.sendMessage(TextUtil.parse(" <gray>SHA-1 guardado en config.yml:</gray> <yellow>" + res.sha1Hex() + "</yellow>"));
                    if (plugin.getConfig().getBoolean("resource-pack.enabled", false)) {
                        int sent = 0;
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            plugin.getEmojiListener().upgradeInventoryItems(p);
                            if (plugin.getEmojiListener().sendPack(p)) sent++;
                        }
                        if (sent > 0) {
                            sender.sendMessage(TextUtil.parse(" <aqua>Enviado automáticamente a " + sent + " jugador(es) conectados.</aqua>"));
                        }
                    }
                } catch (Exception e) {
                    sender.sendMessage(TextUtil.prefixed("<red>Error compilando Resource Pack: " + e.getMessage() + "</red>"));
                }
            }
            case "dar" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /titems dar <jugador> <id></yellow>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                CustomItemDef def = CustomItemDef.fromId(args[2]);
                if (target == null || def == null) {
                    sender.sendMessage(TextUtil.prefixed("<red>Jugador o ítem inválido.</red>"));
                    return true;
                }
                target.getInventory().addItem(plugin.getRegistry().createItem(def));
                sender.sendMessage(TextUtil.prefixed("<green>Entregado</green> " + def.getDisplayName() + " <gray>a <white>" + target.getName() + "</white>.</gray>"));
            }
            default -> sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /titems [pack|emojis|dar|buildpack|reload]</yellow>"));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<>(List.of("pack", "emojis"));
            if (sender.hasPermission("trajano.items.admin")) opts.addAll(List.of("dar", "buildpack", "reload"));
            return opts.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("dar")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("dar")) {
            List<String> ids = new ArrayList<>();
            for (CustomItemDef d : CustomItemDef.values()) ids.add(d.getId());
            return ids.stream().filter(s -> s.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}
