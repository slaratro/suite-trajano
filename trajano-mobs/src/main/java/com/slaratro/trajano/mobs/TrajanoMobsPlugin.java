package com.slaratro.trajano.mobs;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.mobs.listener.MobLevelListener;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class TrajanoMobsPlugin extends JavaPlugin implements CommandExecutor {

    private Economy economy;
    private MobLevelListener mobListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.mobListener = new MobLevelListener(this);
        getServer().getPluginManager().registerEvents(mobListener, this);

        PluginCommand cmd = getCommand("tmobs");
        if (cmd != null) cmd.setExecutor(this);

        getLogger().info("TrajanoMobs v2.0.0 iniciado (Niveles por distancia + Mini-Jefes).");
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoMobs desactivado limpiamente.");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("trajano.mobs.admin")) {
            sender.sendMessage(TextUtil.prefixed("<red>Sin permisos.</red>"));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(TextUtil.prefixed("<green>¡TrajanoMobs recargado en caliente!</green>"));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("boss") && sender instanceof Player p) {
            LivingEntity mob = (LivingEntity) p.getWorld().spawnEntity(p.getLocation().add(3, 0, 0), EntityType.ZOMBIE);
            mobListener.applyLevel(mob, 20, true);
            TextUtil.send(p, "<gold>Mini-Jefe Nv.20 invocado frente a ti.</gold>");
            return true;
        }
        sender.sendMessage(TextUtil.prefixed("<yellow>Uso: /tmobs [reload|boss]</yellow>"));
        return true;
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) this.economy = rsp.getProvider();
    }

    public Economy getEconomy() { return economy; }
}
