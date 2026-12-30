package com.slaratro.trajano.util;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.util.service.SitManager;
import com.slaratro.trajano.util.service.WelcomeBookService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

public final class TrajanoUtilPlugin extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private WelcomeBookService welcomeBookService;
    private SitManager sitManager;
    private boolean authMeHooked = false;

    @Override
    public void onEnable() {
        this.welcomeBookService = new WelcomeBookService(this);
        this.sitManager = new SitManager(this);

        getServer().getPluginManager().registerEvents(sitManager, this);
        getServer().getPluginManager().registerEvents(this, this);
        hookAuthMeLoginEvent();

        PluginCommand guiaCmd = getCommand("guia");
        if (guiaCmd != null) {
            guiaCmd.setExecutor(this);
            guiaCmd.setTabCompleter(this);
        }
        PluginCommand sitCmd = getCommand("sit");
        if (sitCmd != null) {
            sitCmd.setExecutor(this);
            sitCmd.setTabCompleter(this);
        }

        getLogger().info("TrajanoUtil v2.0.0 iniciado (Libro Guía post-AuthMe=" + authMeHooked + " + /sit).");
    }

    @SuppressWarnings("unchecked")
    private void hookAuthMeLoginEvent() {
        if (getServer().getPluginManager().getPlugin("AuthMe") == null) return;
        try {
            Class<? extends Event> loginEventClass =
                (Class<? extends Event>) Class.forName("fr.xephi.authme.events.LoginEvent");
            Method getPlayerMethod = loginEventClass.getMethod("getPlayer");
            getServer().getPluginManager().registerEvent(
                loginEventClass,
                this,
                EventPriority.MONITOR,
                (listener, event) -> {
                    if (loginEventClass.isInstance(event)) {
                        try {
                            Player p = (Player) getPlayerMethod.invoke(event);
                            welcomeBookService.handleFirstLogin(p);
                        } catch (Throwable ignored) {}
                    }
                },
                this,
                true
            );
            this.authMeHooked = true;
        } catch (Throwable t) {
            getLogger().warning("No se pudo enlazar AuthMe LoginEvent, usando PlayerJoinEvent fallback: " + t.getMessage());
        }
    }

    @org.bukkit.event.EventHandler
    public void onJoinFallback(PlayerJoinEvent event) {
        if (!authMeHooked) {
            welcomeBookService.handleFirstLogin(event.getPlayer());
        }
    }

    @Override
    public void onDisable() {
        if (sitManager != null) sitManager.shutdown();
        HandlerList.unregisterAll((org.bukkit.plugin.Plugin) this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoUtil desactivado limpiamente.");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo jugadores pueden usar /" + command.getName());
            return true;
        }

        if (command.getName().equalsIgnoreCase("guia")) {
            if (args.length > 0 && (args[0].equalsIgnoreCase("libro") || args[0].equalsIgnoreCase("dar") || args[0].equalsIgnoreCase("recibir"))) {
                welcomeBookService.givePhysicalBook(player);
            } else {
                welcomeBookService.openBook(player);
            }
            return true;
        }

        if (command.getName().equalsIgnoreCase("sit")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("toggle")) {
                sitManager.toggleStairSit(player);
            } else {
                sitManager.sitAtFeet(player);
            }
            return true;
        }
        return false;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String p = args[0].toLowerCase(Locale.ROOT);
        if (command.getName().equalsIgnoreCase("guia")) {
            return List.of("libro").stream().filter(s -> s.startsWith(p)).toList();
        }
        if (command.getName().equalsIgnoreCase("sit")) {
            return List.of("toggle").stream().filter(s -> s.startsWith(p)).toList();
        }
        return List.of();
    }
}
