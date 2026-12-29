package com.slaratro.trajano.generador;

import com.slaratro.trajano.generador.command.GeneratorCommand;
import com.slaratro.trajano.generador.gui.GeneratorMenu;
import com.slaratro.trajano.generador.listener.CobbleGeneratorListener;
import com.slaratro.trajano.generador.service.GeneratorTableService;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoGeneradorPlugin extends JavaPlugin {

    private GeneratorTableService tableService;
    private GeneratorMenu menu;
    private boolean generatorEnabled = true;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.generatorEnabled = getConfig().getBoolean("general.enabled", true);

        this.tableService = new GeneratorTableService(this);
        this.tableService.load();
        this.menu = new GeneratorMenu(this);

        getServer().getPluginManager().registerEvents(new CobbleGeneratorListener(this), this);
        getServer().getPluginManager().registerEvents(menu, this);

        PluginCommand cmd = getCommand("generador");
        if (cmd != null) {
            GeneratorCommand exec = new GeneratorCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        getLogger().info("TrajanoGenerador v2.0.0 iniciado (Ores y Bloques de mineral en generadores de Cobble/Stone).");
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoGenerador desactivado limpiamente.");
    }

    public GeneratorTableService getTableService() { return tableService; }
    public GeneratorMenu getMenu() { return menu; }
    public boolean isGeneratorEnabled() { return generatorEnabled; }
    public void setGeneratorEnabled(boolean enabled) { this.generatorEnabled = enabled; }
}
