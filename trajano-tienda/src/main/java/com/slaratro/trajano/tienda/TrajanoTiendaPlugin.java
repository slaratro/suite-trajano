package com.slaratro.trajano.tienda;

import com.slaratro.trajano.tienda.command.ShopCommands;
import com.slaratro.trajano.tienda.gui.SellChestMenu;
import com.slaratro.trajano.tienda.gui.ShopMenu;
import com.slaratro.trajano.tienda.service.ShopManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoTiendaPlugin extends JavaPlugin {

    private Economy economy;
    private ShopManager shopManager;
    private ShopMenu menu;
    private SellChestMenu sellChestMenu;

    @Override
    public void onEnable() {
        if (!setupEconomy()) {
            getLogger().severe("No se encontró Vault Economy. Desactivando TrajanoTienda.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.shopManager = new ShopManager(this);
        this.shopManager.load();
        this.menu = new ShopMenu(this);
        this.sellChestMenu = new SellChestMenu(this);

        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(sellChestMenu, this);

        ShopCommands exec = new ShopCommands(this);
        PluginCommand tiendaCmd = getCommand("tienda");
        if (tiendaCmd != null) {
            tiendaCmd.setExecutor(exec);
            tiendaCmd.setTabCompleter(exec);
        }
        PluginCommand venderCmd = getCommand("vender");
        if (venderCmd != null) {
            venderCmd.setExecutor(exec);
            venderCmd.setTabCompleter(exec);
        }

        getLogger().info("TrajanoTienda v2.0.0 iniciado correctamente (reemplaza EconomyShopGUI).");
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoTienda desactivado limpiamente.");
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        this.economy = rsp.getProvider();
        return this.economy != null;
    }

    public Economy getEconomy() { return economy; }
    public ShopManager getShopManager() { return shopManager; }
    public ShopMenu getMenu() { return menu; }
    public SellChestMenu getSellChestMenu() { return sellChestMenu; }
}
