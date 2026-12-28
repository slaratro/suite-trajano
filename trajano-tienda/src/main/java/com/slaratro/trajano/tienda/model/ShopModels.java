package com.slaratro.trajano.tienda.model;

import org.bukkit.Material;

import java.util.List;

public final class ShopModels {

    public record ShopItem(Material material, double baseBuy, double baseSell) {}

    public record ShopCategory(
        String id,
        String displayName,
        Material icon,
        String description,
        List<ShopItem> items
    ) {}
}
