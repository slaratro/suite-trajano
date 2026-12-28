package com.slaratro.trajano.enchants.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.enchants.TrajanoEnchantsPlugin;
import com.slaratro.trajano.enchants.model.CustomEnchantType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class EnchantShopMenu implements Listener {

    public static final class ShopHolder implements InventoryHolder {
        private Inventory inv;
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoEnchantsPlugin plugin;
    private final NamespacedKey enchantBuyKey;

    public EnchantShopMenu(TrajanoEnchantsPlugin plugin) {
        this.plugin = plugin;
        this.enchantBuyKey = new NamespacedKey(plugin, "shop_enchant_id");
    }

    public void open(Player player) {
        List<CustomEnchantType> enabled = new ArrayList<>();
        for (CustomEnchantType t : CustomEnchantType.values()) {
            if (plugin.getEnchantManager().isEnabled(t)) enabled.add(t);
        }

        // Formulario nativo Bedrock
        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            List<String> buttons = new ArrayList<>();
            for (CustomEnchantType t : enabled) {
                double price = plugin.getEnchantManager().getPrice(t);
                buttons.add(t.getDisplayName() + " (" + t.getTargetLabel() + ") - $" + TextUtil.formatMoney(price));
            }
            String desc = "Compra libros de encantamientos exclusivos de Trajano y combínalos en un Yunque.";
            boolean sent = BedrockForms.sendSimpleForm(player, "Encantamientos Trajano", desc, buttons, idx ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < enabled.size()) {
                        buyBook(player, enabled.get(idx));
                    }
                })
            );
            if (sent) return;
        }

        ShopHolder holder = new ShopHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<gradient:#a855f7:#38bdf8><bold>Encantamientos Trajano</bold></gradient>"));
        holder.setInv(inv);

        ItemStack bg = ItemBuilder.filler(Material.PURPLE_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        int[] slots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < enabled.size() && i < slots.length; i++) {
            CustomEnchantType t = enabled.get(i);
            double price = plugin.getEnchantManager().getPrice(t);
            inv.setItem(slots[i], new ItemBuilder(t.getIcon())
                .name(t.getColorTag() + "<bold>✦ " + t.getDisplayName() + "</bold> <dark_gray>(Máx. " + TextUtil.toRoman(t.getMaxLevel()) + ")</dark_gray>")
                .lore(
                    "<gray>" + t.getDescription() + "</gray>",
                    "",
                    "<gray>Herramienta:</gray> <white>" + t.getTargetLabel() + "</white>",
                    "<gray>Precio Libro Nv.I:</gray> <green>$" + TextUtil.formatMoney(price) + "</green>",
                    "<dark_gray>Combina 2 libros iguales en Yunque para subir nivel</dark_gray>",
                    "<dark_gray>Tip: Mantén Shift al usar para pausar el efecto</dark_gray>",
                    "",
                    "<yellow>▶ Click para comprar libro</yellow>"
                )
                .glow(true)
                .hideFlags()
                .pdc(enchantBuyKey, t.name())
                .build());
        }

        player.openInventory(inv);
    }

    private void buyBook(Player player, CustomEnchantType type) {
        if (plugin.getEconomy() == null) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Economía (Vault) no disponible para comprar libros.</red>");
            return;
        }

        double price = plugin.getEnchantManager().getPrice(type);
        if (!plugin.getEconomy().has(player, price)) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Te falta dinero! Necesitas</red> <green>$" + TextUtil.formatMoney(price) + "</green><red>.</red>");
            return;
        }

        plugin.getEconomy().withdrawPlayer(player, price);
        ItemStack book = plugin.getEnchantManager().createBook(type, 1);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(book);
        for (ItemStack rem : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }

        TextUtil.playLevelUp(player);
        TextUtil.send(player, "<green>Compraste el libro</green> " + type.getColorTag() + type.getDisplayName() + " <gray>por $" + TextUtil.formatMoney(price) + ". Combínalo en un Yunque!</gray>");
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta()) return;

        String name = item.getItemMeta().getPersistentDataContainer().get(enchantBuyKey, PersistentDataType.STRING);
        if (name == null) return;

        CustomEnchantType type = CustomEnchantType.valueOf(name);
        buyBook(player, type);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }
}
