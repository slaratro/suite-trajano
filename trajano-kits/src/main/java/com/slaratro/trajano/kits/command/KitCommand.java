package com.slaratro.trajano.kits.command;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.kits.TrajanoKitsPlugin;
import com.slaratro.trajano.kits.model.KitDefinition;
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

public final class KitCommand implements CommandExecutor, TabCompleter {

    private final TrajanoKitsPlugin plugin;

    public KitCommand(TrajanoKitsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("trajano.kit.admin")) {
                sender.sendMessage(TextUtil.prefixed("<red>No tienes permisos.</red>"));
                return true;
            }
            plugin.getKitManager().load();
            sender.sendMessage(TextUtil.prefixed("<green>¡kits.yml recargado en caliente sin reiniciar!</green>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden reclamar kits (o usa /kit reload).");
            return true;
        }

        if (args.length == 0) {
            plugin.getMenu().openMain(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("crear")) {
            if (!player.hasPermission("trajano.kit.admin")) {
                TextUtil.send(player, "<red>Sin permisos.</red>");
                return true;
            }
            if (args.length < 2) {
                TextUtil.send(player, "<yellow>Uso: /kit crear <nombre> [cooldownSegundos]</yellow>");
                return true;
            }
            long cd = args.length >= 3 ? parseLong(args[2], 604800L) : 604800L;
            if (plugin.getKitManager().createFromInventory(player, args[1], cd)) {
                TextUtil.playLevelUp(player);
                TextUtil.send(player, "<green>¡Kit <white>" + args[1] + "</white> creado desde tu inventario y guardado en kits.yml!</green>");
            } else {
                TextUtil.playError(player);
                TextUtil.send(player, "<red>No se pudo crear el kit (asegúrate de tener ítems en tu inventario).</red>");
            }
            return true;
        }

        if (sub.equals("eliminar")) {
            if (!player.hasPermission("trajano.kit.admin")) return true;
            if (args.length < 2) {
                TextUtil.send(player, "<yellow>Uso: /kit eliminar <nombre></yellow>");
                return true;
            }
            if (plugin.getKitManager().deleteKit(args[1])) {
                TextUtil.send(player, "<green>Kit eliminado correctamente.</green>");
            } else {
                TextUtil.send(player, "<red>Ese kit no existe.</red>");
            }
            return true;
        }

        KitDefinition kit = plugin.getKitManager().getKit(sub);
        if (kit != null) {
            plugin.getKitManager().claimKit(player, kit);
        } else {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Kit no encontrado. Usa <white>/kit</white> para abrir el menú.</red>");
        }
        return true;
    }

    private long parseLong(String s, long def) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return def; }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String p = args[0].toLowerCase(Locale.ROOT);
        List<String> opts = new ArrayList<>();
        for (KitDefinition k : plugin.getKitManager().getAllKits()) opts.add(k.id());
        if (sender.hasPermission("trajano.kit.admin")) {
            opts.addAll(List.of("crear", "eliminar", "reload"));
        }
        return opts.stream().filter(s -> s.startsWith(p)).toList();
    }
}
