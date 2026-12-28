package com.slaratro.trajano.subastas;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.subastas.command.AuctionCommand;
import com.slaratro.trajano.subastas.gui.AuctionMenu;
import com.slaratro.trajano.subastas.service.AuctionManager;
import com.slaratro.trajano.subastas.storage.AuctionDatabase;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class TrajanoSubastasPlugin extends JavaPlugin implements Listener {

    private Economy economy;
    private AuctionDatabase database;
    private AuctionManager auctionManager;
    private AuctionMenu menu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!setupEconomy()) {
            getLogger().severe("No se encontró Vault Economy. Desactivando TrajanoSubastas.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.database = new AuctionDatabase(this);
        try {
            this.database.init();
        } catch (Exception e) {
            getLogger().severe("Error SQLite en TrajanoSubastas: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.auctionManager = new AuctionManager(this);
        this.auctionManager.loadAll();
        this.menu = new AuctionMenu(this);

        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(this, this);

        // Limpieza periódica de subastas vencidas cada 5 minutos
        Bukkit.getScheduler().runTaskTimer(this, () -> auctionManager.sweepExpired(), 6000L, 6000L);

        PluginCommand cmd = getCommand("ah");
        if (cmd != null) {
            AuctionCommand exec = new AuctionCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        getLogger().info("TrajanoSubastas v2.0.0 iniciado correctamente (reemplaza PlayerAuctions).");
    }

    @Override
    public void onDisable() {
        if (database != null) database.close();
        HandlerList.unregisterAll((org.bukkit.plugin.Plugin) this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoSubastas desactivado limpiamente.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!event.getPlayer().isOnline()) return;
            List<String> msgs = database.consumeNotifications(event.getPlayer().getUniqueId());
            for (String m : msgs) {
                TextUtil.send(event.getPlayer(), m);
            }
            int expired = auctionManager.getPlayerListings(event.getPlayer().getUniqueId(), true).size();
            if (expired > 0) {
                TextUtil.send(event.getPlayer(), "<light_purple>Tienes <white>" + expired + "</white> ítem(s) expirado(s) en <white>/ah expirados</white> esperando ser reclamados.</light_purple>");
            }
        }, 50L);
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        this.economy = rsp.getProvider();
        return this.economy != null;
    }

    public Economy getEconomy() { return economy; }
    public AuctionDatabase getDatabase() { return database; }
    public AuctionManager getAuctionManager() { return auctionManager; }
    public AuctionMenu getMenu() { return menu; }
}
