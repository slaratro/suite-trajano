package com.slaratro.trajano.enchants;

import com.slaratro.trajano.enchants.command.EnchantCommand;
import com.slaratro.trajano.enchants.gui.EnchantShopMenu;
import com.slaratro.trajano.enchants.listener.AnvilAndTableListener;
import com.slaratro.trajano.enchants.listener.EnchantEffectsListener;
import com.slaratro.trajano.enchants.service.EnchantManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoEnchantsPlugin extends JavaPlugin {

    private Economy economy;
    private EnchantManager enchantManager;
    private EnchantShopMenu shopMenu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.enchantManager = new EnchantManager(this);
        this.shopMenu = new EnchantShopMenu(this);

        getServer().getPluginManager().registerEvents(new AnvilAndTableListener(this), this);
        getServer().getPluginManager().registerEvents(new EnchantEffectsListener(this), this);
        getServer().getPluginManager().registerEvents(shopMenu, this);

        PluginCommand cmd = getCommand("tenchant");
        if (cmd != null) {
            EnchantCommand executor = new EnchantCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("TrajanoEnchants v2.0.0 iniciado (Deshojador, Talador, Fundición, Imán, Cosechador, Veta).");
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoEnchants desactivado limpiamente.");
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() { return economy; }
    public EnchantManager getEnchantManager() { return enchantManager; }
    public EnchantShopMenu getShopMenu() { return shopMenu; }
}
