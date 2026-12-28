package com.slaratro.trajano.eventos;

import com.slaratro.trajano.eventos.command.DiarioCommand;
import com.slaratro.trajano.eventos.command.EventoCommand;
import com.slaratro.trajano.eventos.gui.DailyStreakMenu;
import com.slaratro.trajano.eventos.listener.EventGameplayListener;
import com.slaratro.trajano.eventos.papi.EventosPapiExpansion;
import com.slaratro.trajano.eventos.service.DailyStreakService;
import com.slaratro.trajano.eventos.service.ServerEventManager;
import com.slaratro.trajano.eventos.storage.StreakDatabase;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoEventosPlugin extends JavaPlugin {

    private Economy economy;
    private StreakDatabase database;
    private DailyStreakService streakService;
    private DailyStreakMenu streakMenu;
    private ServerEventManager eventManager;
    private EventosPapiExpansion papiExpansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.database = new StreakDatabase(this);
        try {
            this.database.init();
        } catch (Exception e) {
            getLogger().severe("No se pudo inicializar SQLite en TrajanoEventos: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.streakService = new DailyStreakService(this);
        this.streakMenu = new DailyStreakMenu(this);
        this.eventManager = new ServerEventManager(this);
        this.eventManager.startScheduler();

        getServer().getPluginManager().registerEvents(streakMenu, this);
        getServer().getPluginManager().registerEvents(new EventGameplayListener(this), this);

        PluginCommand diarioCmd = getCommand("diario");
        if (diarioCmd != null) {
            diarioCmd.setExecutor(new DiarioCommand(this));
        }
        PluginCommand eventoCmd = getCommand("evento");
        if (eventoCmd != null) {
            EventoCommand exec = new EventoCommand(this);
            eventoCmd.setExecutor(exec);
            eventoCmd.setTabCompleter(exec);
        }

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            this.papiExpansion = new EventosPapiExpansion(this);
            this.papiExpansion.register();
        }

        getLogger().info("TrajanoEventos v2.0.0 iniciado (Racha 7 días + Eventos Automáticos).");
    }

    @Override
    public void onDisable() {
        if (papiExpansion != null) {
            papiExpansion.unregister();
            papiExpansion = null;
        }
        if (eventManager != null) {
            eventManager.stopScheduler();
            eventManager.stopActiveEvent(false);
        }
        if (database != null) {
            database.close();
        }
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoEventos desactivado limpiamente.");
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() { return economy; }
    public StreakDatabase getDatabase() { return database; }
    public DailyStreakService getStreakService() { return streakService; }
    public DailyStreakMenu getStreakMenu() { return streakMenu; }
    public ServerEventManager getEventManager() { return eventManager; }
}
