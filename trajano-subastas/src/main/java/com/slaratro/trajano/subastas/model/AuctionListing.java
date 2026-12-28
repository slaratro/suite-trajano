package com.slaratro.trajano.subastas.model;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

public record AuctionListing(
    long id,
    UUID sellerUuid,
    String sellerName,
    ItemStack item,
    double price,
    long createdAtMs,
    long expiresAtMs,
    boolean expiredBin
) {
    public boolean isExpired(long nowMs) {
        return expiredBin || nowMs >= expiresAtMs;
    }
}
