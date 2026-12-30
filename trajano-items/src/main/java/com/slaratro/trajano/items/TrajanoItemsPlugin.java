package com.slaratro.trajano.items;

import com.slaratro.trajano.items.command.ItemsCommand;
import com.slaratro.trajano.items.gui.ItemsCatalogMenu;
import com.slaratro.trajano.items.listener.AbilityAndArmorListener;
import com.slaratro.trajano.items.listener.ChatEmojiAndPackListener;
import com.slaratro.trajano.items.listener.FurnitureListener;
import com.slaratro.trajano.items.service.CustomItemRegistry;
import com.slaratro.trajano.items.service.ResourcePackBuilder;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public final class TrajanoItemsPlugin extends JavaPlugin {

    private CustomItemRegistry registry;
    private ResourcePackBuilder packBuilder;
    private AbilityAndArmorListener abilityListener;
    private FurnitureListener furnitureListener;
    private ChatEmojiAndPackListener emojiListener;
    private ItemsCatalogMenu catalogMenu;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.registry = new CustomItemRegistry(this);
        this.registry.registerRecipes();

        this.packBuilder = new ResourcePackBuilder(this);
        this.packBuilder.ensureDefaultStructure();

        this.abilityListener = new AbilityAndArmorListener(this);
        this.abilityListener.startArmorTask();
        this.furnitureListener = new FurnitureListener(this);
        this.emojiListener = new ChatEmojiAndPackListener(this);
        this.catalogMenu = new ItemsCatalogMenu(this);

        getServer().getPluginManager().registerEvents(abilityListener, this);
        getServer().getPluginManager().registerEvents(furnitureListener, this);
        getServer().getPluginManager().registerEvents(emojiListener, this);
        getServer().getPluginManager().registerEvents(catalogMenu, this);

        PluginCommand cmd = getCommand("titems");
        if (cmd != null) {
            ItemsCommand exec = new ItemsCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        getLogger().info("TrajanoItems v2.0.0 iniciado (Armas/Armaduras Custom, Muebles 3D, Emojis y ResourcePack).");
    }

    @Override
    public void onDisable() {
        if (abilityListener != null) abilityListener.shutdown();
        if (furnitureListener != null) furnitureListener.shutdown();
        if (registry != null) registry.unregisterRecipes();
        HandlerList.unregisterAll(this);
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("TrajanoItems desactivado limpiamente.");
    }

    public CustomItemRegistry getRegistry() { return registry; }
    public ResourcePackBuilder getPackBuilder() { return packBuilder; }
    public ChatEmojiAndPackListener getEmojiListener() { return emojiListener; }
    public ItemsCatalogMenu getCatalogMenu() { return catalogMenu; }
}
