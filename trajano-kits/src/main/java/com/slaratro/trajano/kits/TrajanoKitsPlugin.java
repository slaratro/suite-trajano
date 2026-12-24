package com.slaratro.trajano.kits;

import com.slaratro.trajano.kits.command.KitCommand;
import com.slaratro.trajano.kits.gui.KitsMenu;
import com.slaratro.trajano.kits.service.KitManager;
import com.slaratro.trajano.kits.storage.CooldownDatabase;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoKitsPlugin extends JavaPlugin {

    private CooldownDatabase cooldownDatabase;
    private KitManager kitManager;
    private KitsMenu menu;

    @Override
    public void onEnable() {
        this.cooldownDatabase = new CooldownDatabase(this);
        try {
            this.cooldownDatabase.init();
        } catch (Exception e) {
            getLogger().severe("No se pudo inicializar SQLite en TrajanoKits: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.kitManager = new KitManager(this);
        this.kitManager.load();
        this.menu = new KitsMenu(this);

        getServer().getPluginManager().registerEvents(menu, this);

        PluginCommand cmd = getCommand("kit");
        if (cmd != null) {
            KitCommand executor = new KitCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("TrajanoKits v2.0.0 iniciado correctamente (Suite Trajano).");
    }

    @Override
    public void onDisable() {
        if (cooldownDatabase != null) {
            cooldownDatabase.close();
        }
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoKits desactivado limpiamente.");
    }

    public CooldownDatabase getCooldownDatabase() { return cooldownDatabase; }
    public KitManager getKitManager() { return kitManager; }
    public KitsMenu getMenu() { return menu; }
}
