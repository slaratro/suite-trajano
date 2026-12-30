package com.slaratro.trajano.tienda.gui;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.tienda.TrajanoTiendaPlugin;
import com.slaratro.trajano.tienda.model.ShopModels.ShopItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Menú cofre interactivo de /vender: el jugador deposita todo lo que quiera vender
 * y al cerrar el inventario se vende automáticamente lo vendible y se devuelve seguro lo demás.
 */
public final class SellChestMenu implements Listener {

    public static final class SellHolder implements InventoryHolder {
        private Inventory inv;
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoTiendaPlugin plugin;

    public SellChestMenu(TrajanoTiendaPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        SellHolder holder = new SellHolder();
        Inventory inv = Bukkit.createInventory(
            holder,
            54,
            TextUtil.parse("<gradient:#fbbf24:#f97316><bold>Deposita aquí para Vender</bold></gradient>")
        );
        holder.setInv(inv);
        TextUtil.playClick(player);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof SellHolder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory inv = event.getInventory();
        int soldCount = 0;
        double totalEarned = 0.0;
        int returnedCount = 0;

        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) continue;

            inv.setItem(i, null);

            if (plugin.getShopManager().isProtectedCustomItem(stack)) {
                returnSafely(player, stack);
                returnedCount += stack.getAmount();
                continue;
            }

            ShopItem shopItem = plugin.getShopManager().getItem(stack.getType());
            if (shopItem == null) {
                returnSafely(player, stack);
                returnedCount += stack.getAmount();
                continue;
            }

            double unitPrice = plugin.getShopManager().getSellPrice(shopItem);
            if (unitPrice <= 0) {
                returnSafely(player, stack);
                returnedCount += stack.getAmount();
                continue;
            }

            int qty = stack.getAmount();
            soldCount += qty;
            totalEarned += unitPrice * qty;
            plugin.getShopManager().recordSaleDemand(shopItem.material(), qty);
        }

        if (soldCount > 0) {
            totalEarned = Math.round(totalEarned * 100.0) / 100.0;
            plugin.getEconomy().depositPlayer(player, totalEarned);
            TextUtil.playLevelUp(player);
            TextUtil.send(
                player,
                "<green>¡Vendiste <white>" + soldCount + "</white> objeto(s) por <yellow><bold>$" + TextUtil.formatMoney(totalEarned) + "</bold></yellow>!</green>"
            );
            TextUtil.sendActionBar(player, "<green>+$" + TextUtil.formatMoney(totalEarned) + "</green> <gray>(" + soldCount + " ítems vendidos)</gray>");
        } else if (returnedCount > 0) {
            TextUtil.playError(player);
        }

        if (returnedCount > 0) {
            TextUtil.send(
                player,
                "<yellow>Se devolvieron <white>" + returnedCount + "</white> objeto(s) que no se pueden vender (o estaban encantados/renombrados).</yellow>"
            );
        }
    }

    private void returnSafely(Player player, ItemStack stack) {
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
        for (ItemStack rem : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }
    }
}
