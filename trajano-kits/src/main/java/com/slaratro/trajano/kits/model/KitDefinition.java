package com.slaratro.trajano.kits.model;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public record KitDefinition(
    String id,
    String displayName,
    String description,
    Material icon,
    long cooldownSeconds,
    boolean requirePermission,
    List<ItemStack> items
) {
    public String permissionNode() {
        return "trajano.kit." + id;
    }
}
