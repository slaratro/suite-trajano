package com.slaratro.trajano.laburos.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public final class LaburosMenuHolder implements InventoryHolder {

    public enum MenuType { MAIN, CONTRACTS }

    private final MenuType type;
    private Inventory inventory;

    public LaburosMenuHolder(MenuType type) {
        this.type = type;
    }

    public MenuType getType() { return type; }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
