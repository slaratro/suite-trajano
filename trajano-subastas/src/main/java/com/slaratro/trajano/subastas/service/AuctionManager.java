package com.slaratro.trajano.subastas.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.subastas.TrajanoSubastasPlugin;
import com.slaratro.trajano.subastas.model.AuctionListing;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AuctionManager {

    public enum SortMode {
        NEWEST("Más recientes"),
        CHEAPEST("Menor precio"),
        EXPENSIVE("Mayor precio");
        private final String label;
        SortMode(String label) { this.label = label; }
        public String getLabel() { return label; }
        public SortMode next() {
            return switch (this) {
                case NEWEST -> CHEAPEST;
                case CHEAPEST -> EXPENSIVE;
                case EXPENSIVE -> NEWEST;
            };
        }
    }

    private final TrajanoSubastasPlugin plugin;
    private final Map<Long, AuctionListing> listings = new ConcurrentHashMap<>();

    public AuctionManager(TrajanoSubastasPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        listings.clear();
        for (AuctionListing l : plugin.getDatabase().loadAll()) {
            listings.put(l.id(), l);
        }
        sweepExpired();
        plugin.getLogger().info("Cargadas " + listings.size() + " subastas en memoria.");
    }

    public void sweepExpired() {
        long now = System.currentTimeMillis();
        for (AuctionListing l : new ArrayList<>(listings.values())) {
            if (!l.expiredBin() && now >= l.expiresAtMs()) {
                AuctionListing moved = new AuctionListing(l.id(), l.sellerUuid(), l.sellerName(), l.item(), l.price(), l.createdAtMs(), l.expiresAtMs(), true);
                listings.put(l.id(), moved);
                plugin.getDatabase().markExpired(l.id());
            }
        }
    }

    public AuctionListing getById(long id) {
        return listings.get(id);
    }

    public List<AuctionListing> getActiveListings(SortMode sort, String searchFilter) {
        sweepExpired();
        String q = searchFilter == null ? "" : searchFilter.trim().toLowerCase(Locale.ROOT);
        List<AuctionListing> active = new ArrayList<>();
        for (AuctionListing l : listings.values()) {
            if (l.expiredBin()) continue;
            if (!q.isEmpty() && !matchesQuery(l, q)) continue;
            active.add(l);
        }
        Comparator<AuctionListing> cmp = switch (sort) {
            case NEWEST -> Comparator.comparingLong(AuctionListing::createdAtMs).reversed();
            case CHEAPEST -> Comparator.comparingDouble(AuctionListing::price);
            case EXPENSIVE -> Comparator.comparingDouble(AuctionListing::price).reversed();
        };
        active.sort(cmp);
        return active;
    }

    public List<AuctionListing> getPlayerListings(UUID uuid, boolean expiredOnly) {
        sweepExpired();
        List<AuctionListing> out = new ArrayList<>();
        for (AuctionListing l : listings.values()) {
            if (l.sellerUuid().equals(uuid) && l.expiredBin() == expiredOnly) {
                out.add(l);
            }
        }
        out.sort(Comparator.comparingLong(AuctionListing::createdAtMs).reversed());
        return out;
    }

    public boolean createListing(Player seller, double price) {
        ItemStack hand = seller.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR || hand.getAmount() <= 0) {
            TextUtil.playError(seller);
            TextUtil.send(seller, "<red>Debes sostener en la mano el ítem que quieres subastar.</red>");
            return false;
        }

        double min = plugin.getConfig().getDouble("general.min-price", 10.0);
        double max = plugin.getConfig().getDouble("general.max-price", 10_000_000.0);
        if (Double.isNaN(price) || Double.isInfinite(price) || price < min || price > max) {
            TextUtil.playError(seller);
            TextUtil.send(seller, "<red>El precio debe estar entre <green>$" + TextUtil.formatMoney(min) + "</green> y <green>$" + TextUtil.formatMoney(max) + "</green>.</red>");
            return false;
        }

        int maxListings = plugin.getConfig().getInt("general.max-listings-per-player", 6);
        int current = getPlayerListings(seller.getUniqueId(), false).size();
        if (current >= maxListings && !seller.hasPermission("trajano.subastas.admin")) {
            TextUtil.playError(seller);
            TextUtil.send(seller, "<red>Alcanzaste el límite de <white>" + maxListings + "</white> subastas activas.</red>");
            return false;
        }

        ItemStack copy = hand.clone();
        long now = System.currentTimeMillis();
        long durationMs = plugin.getConfig().getLong("general.duration-hours", 48L) * 3600_000L;
        long id = plugin.getDatabase().insertListing(seller.getUniqueId(), seller.getName(), copy, price, now, now + durationMs);
        if (id < 0) {
            TextUtil.send(seller, "<red>Error guardando la subasta. Intenta de nuevo.</red>");
            return false;
        }

        seller.getInventory().setItemInMainHand(null);
        AuctionListing created = new AuctionListing(id, seller.getUniqueId(), seller.getName(), copy, price, now, now + durationMs, false);
        listings.put(id, created);

        TextUtil.playOk(seller);
        String itemName = readableItemName(copy);
        TextUtil.send(seller, "<green>Publicaste</green> <white>" + copy.getAmount() + "x " + itemName + "</white> <gray>por</gray> <green>$" + TextUtil.formatMoney(price) + "</green><gray>!</gray>");

        double broadcastMin = plugin.getConfig().getDouble("general.broadcast-threshold", 2500.0);
        if (price >= broadcastMin) {
            Bukkit.broadcast(TextUtil.prefixed("<yellow>" + seller.getName() + "</yellow> <gray>publicó en <white>/ah</white>:</gray> <aqua>" + copy.getAmount() + "x " + itemName + "</aqua> <gray>por</gray> <green>$" + TextUtil.formatMoney(price) + "</green>"));
        }
        return true;
    }

    public synchronized boolean buyListing(Player buyer, long id) {
        AuctionListing listing = listings.get(id);
        if (listing == null || listing.isExpired(System.currentTimeMillis())) {
            TextUtil.playError(buyer);
            TextUtil.send(buyer, "<red>Esta subasta ya fue comprada o expiró.</red>");
            return false;
        }
        if (listing.sellerUuid().equals(buyer.getUniqueId())) {
            TextUtil.playError(buyer);
            TextUtil.send(buyer, "<red>No puedes comprar tu propia subasta. Cancélala desde <white>/ah mias</white>.</red>");
            return false;
        }
        if (!plugin.getEconomy().has(buyer, listing.price())) {
            TextUtil.playError(buyer);
            TextUtil.send(buyer, "<red>No tienes suficiente dinero (<green>$" + TextUtil.formatMoney(listing.price()) + "</green>).</red>");
            return false;
        }

        // Retiro atómico
        if (listings.remove(id) == null) return false;
        plugin.getDatabase().deleteListing(id);

        double taxRate = plugin.getConfig().getDouble("general.sale-tax-rate", 0.05);
        double sellerPayout = Math.round(listing.price() * (1.0 - taxRate) * 100.0) / 100.0;

        plugin.getEconomy().withdrawPlayer(buyer, listing.price());
        OfflinePlayer sellerOffline = Bukkit.getOfflinePlayer(listing.sellerUuid());
        plugin.getEconomy().depositPlayer(sellerOffline, sellerPayout);

        Map<Integer, ItemStack> overflow = buyer.getInventory().addItem(listing.item().clone());
        for (ItemStack rem : overflow.values()) {
            buyer.getWorld().dropItemNaturally(buyer.getLocation(), rem);
        }

        String itemName = readableItemName(listing.item());
        TextUtil.playLevelUp(buyer);
        TextUtil.send(buyer, "<green>Compraste</green> <white>" + listing.item().getAmount() + "x " + itemName + "</white> <gray>a <yellow>" + listing.sellerName() + "</yellow> por</gray> <green>$" + TextUtil.formatMoney(listing.price()) + "</green><gray>.</gray>");

        String sellerMsg = "<green>¡Vendiste</green> <white>" + listing.item().getAmount() + "x " + itemName + "</white> <gray>a <yellow>" + buyer.getName() + "</yellow> y recibiste</gray> <green>$" + TextUtil.formatMoney(sellerPayout) + "</green><gray>!</gray>";
        Player sellerOnline = Bukkit.getPlayer(listing.sellerUuid());
        if (sellerOnline != null && sellerOnline.isOnline()) {
            TextUtil.playLevelUp(sellerOnline);
            TextUtil.send(sellerOnline, sellerMsg);
        } else {
            plugin.getDatabase().addNotification(listing.sellerUuid(), sellerMsg);
        }
        return true;
    }

    public synchronized boolean cancelOrClaim(Player player, long id) {
        AuctionListing listing = listings.get(id);
        if (listing == null) return false;
        boolean isOwner = listing.sellerUuid().equals(player.getUniqueId());
        if (!isOwner && !player.hasPermission("trajano.subastas.admin")) return false;

        if (listings.remove(id) == null) return false;
        plugin.getDatabase().deleteListing(id);

        Map<Integer, ItemStack> overflow = player.getInventory().addItem(listing.item().clone());
        for (ItemStack rem : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }

        TextUtil.playOk(player);
        TextUtil.send(player, "<green>Recuperaste</green> <white>" + listing.item().getAmount() + "x " + readableItemName(listing.item()) + "</white> <gray>en tu inventario.</gray>");
        return true;
    }

    private boolean matchesQuery(AuctionListing l, String q) {
        if (l.sellerName().toLowerCase(Locale.ROOT).contains(q)) return true;
        if (l.item().getType().name().toLowerCase(Locale.ROOT).replace("_", " ").contains(q)) return true;
        return readableItemName(l.item()).toLowerCase(Locale.ROOT).contains(q);
    }

    public static String readableItemName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return PlainTextComponentSerializer.plainText().serialize(item.getItemMeta().displayName());
        }
        String raw = item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }

    public static String formatRemaining(long expiresAtMs) {
        long remSec = Math.max(0L, (expiresAtMs - System.currentTimeMillis()) / 1000L);
        long h = remSec / 3600;
        long m = (remSec % 3600) / 60;
        return h > 0 ? (h + "h " + m + "m") : (m + "m");
    }
}
