package com.slaratro.trajano.laburos;

import com.slaratro.trajano.laburos.command.LaburoCommand;
import com.slaratro.trajano.laburos.gui.LaburosMenu;
import com.slaratro.trajano.laburos.listener.GuiListener;
import com.slaratro.trajano.laburos.listener.JobActivityListener;
import com.slaratro.trajano.laburos.papi.LaburosPapiExpansion;
import com.slaratro.trajano.laburos.service.ComboService;
import com.slaratro.trajano.laburos.service.ContractService;
import com.slaratro.trajano.laburos.service.JobManager;
import com.slaratro.trajano.laburos.storage.LaburosDatabase;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoLaburosPlugin extends JavaPlugin {

    private Economy economy;
    private LaburosDatabase database;
    private ComboService comboService;
    private ContractService contractService;
    private JobManager jobManager;
    private LaburosMenu menu;
    private LaburosPapiExpansion papiExpansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (!setupEconomy()) {
            getLogger().severe("No se encontró un proveedor de economía de Vault. Desactivando TrajanoLaburos.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.database = new LaburosDatabase(this);
        try {
            this.database.init();
        } catch (Exception e) {
            getLogger().severe("No se pudo inicializar SQLite: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.comboService = new ComboService(this);
        this.comboService.start();
        this.contractService = new ContractService(this);
        this.jobManager = new JobManager(this);
        this.menu = new LaburosMenu(this);

        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(new JobActivityListener(this), this);

        PluginCommand cmd = getCommand("laburo");
        if (cmd != null) {
            LaburoCommand executor = new LaburoCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            this.papiExpansion = new LaburosPapiExpansion(this);
            this.papiExpansion.register();
            getLogger().info("PlaceholderAPI conectado (%mislaburos_*%).");
        }

        getLogger().info("TrajanoLaburos v2.0.0 iniciado correctamente (Suite Trajano).");
    }

    @Override
    public void onDisable() {
        // Limpieza estricta para soportar hot-reload seguro en entorno de pruebas
        if (papiExpansion != null) {
            papiExpansion.unregister();
            papiExpansion = null;
        }
        if (comboService != null) {
            comboService.shutdown();
        }
        if (jobManager != null) {
            jobManager.saveAll();
        }
        if (database != null) {
            database.close();
        }
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoLaburos desactivado limpiamente.");
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        this.economy = rsp.getProvider();
        return this.economy != null;
    }

    public Economy getEconomy() { return economy; }
    public LaburosDatabase getDatabase() { return database; }
    public ComboService getComboService() { return comboService; }
    public ContractService getContractService() { return contractService; }
    public JobManager getJobManager() { return jobManager; }
    public LaburosMenu getMenu() { return menu; }
}
