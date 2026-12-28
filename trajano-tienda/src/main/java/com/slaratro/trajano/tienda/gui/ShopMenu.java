package com.slaratro.trajano.tienda.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.tienda.TrajanoTiendaPlugin;
import com.slaratro.trajano.tienda.model.ShopModels.ShopCategory;
import com.slaratro.trajano.tienda.model.ShopModels.ShopItem;
import com.slaratro.trajano.tienda.service.ShopManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class ShopMenu implements Listener {

    public static final class ShopHolder implements InventoryHolder {
        public enum View { CATEGORIES, ITEMS }
        private final View view;
        private final String categoryId;
        private Inventory inv;

        public ShopHolder(View view, String categoryId) {
            this.view = view;
            this.categoryId = categoryId;
        }
        public View getView() { return view; }
        public String getCategoryId() { return categoryId; }
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoTiendaPlugin plugin;
    private final NamespacedKey actionKey;

    public ShopMenu(TrajanoTiendaPlugin plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "shop_action");
    }

    public void openCategories(Player player) {
        List<ShopCategory> cats = new ArrayList<>(plugin.getShopManager().getCategories());

        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            List<String> buttons = new ArrayList<>();
            for (ShopCategory c : cats) buttons.add(c.id().toUpperCase() + " — " + c.description());
            buttons.add("💰 Vender Mano (/vender mano)");
            buttons.add("💰 Vender Todo el Inventario (/vender todo)");
            boolean sent = BedrockForms.sendSimpleForm(
                player,
                "Tienda Trajano",
                "Saldo: $" + TextUtil.formatMoney(plugin.getEconomy().getBalance(player)),
                buttons,
                idx -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < cats.size()) {
                        openCategory(player, cats.get(idx));
                    } else if (idx == cats.size()) {
                        plugin.getShopManager().sellHand(player);
                    } else if (idx == cats.size() + 1) {
                        plugin.getShopManager().sellAll(player);
                    }
                })
            );
            if (sent) return;
        }

        ShopHolder holder = new ShopHolder(ShopHolder.View.CATEGORIES, null);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<gradient:#34d399:#10b981><bold>Tienda de Trajano</bold></gradient>"));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, border);

        int[] slots = centeredSlots(Math.min(cats.size(), 7));
        for (int i = 0; i < slots.length; i++) {
            ShopCategory c = cats.get(i);
            inv.setItem(slots[i], new ItemBuilder(c.icon())
                .name(c.displayName())
                .lore(
                    "<gray>" + c.description() + "</gray>",
                    "<dark_gray>" + c.items().size() + " productos disponibles</dark_gray>",
                    "",
                    "<yellow>▶ Click para abrir categoría</yellow>"
                )
                .hideFlags()
                .pdc(actionKey, "cat:" + c.id())
                .build());
        }

        inv.setItem(22, new ItemBuilder(Material.GOLD_INGOT)
            .name("<gold><bold>💰 Venta Rápida</bold></gold>")
            .lore(
                "<yellow>▶ Click Izquierdo:</yellow> <white>Vender todo el inventario</white>",
                "<aqua>▶ Click Derecho:</aqua> <white>Vender ítem en mano</white>"
            )
            .pdc(actionKey, "quick_sell")
            .build());

        player.openInventory(inv);
    }

    public void openCategory(Player player, ShopCategory cat) {
        ShopHolder holder = new ShopHolder(ShopHolder.View.ITEMS, cat.id());
        Inventory inv = Bukkit.createInventory(holder, 45, TextUtil.parse(cat.displayName()));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 36; i++) inv.setItem(i, border);
        for (int i = 36; i < 45; i++) inv.setItem(i, bar);

        List<ShopItem> items = cat.items();
        int[] gridSlots = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
        };
        for (int i = 0; i < Math.min(items.size(), gridSlots.length); i++) {
            ShopItem item = items.get(i);
            double buy = plugin.getShopManager().getBuyPrice(item);
            double sell = plugin.getShopManager().getSellPrice(item);
            double mult = plugin.getShopManager().getMultiplier(item.material());
            String trend = mult > 1.03 ? " <red>▲ Alta demanda</red>" : (mult < 0.97 ? " <green>▼ Oferta</green>" : "");

            List<String> lore = new ArrayList<>();
            if (buy > 0) lore.add("<gray>Comprar (x1):</gray> <green>$" + TextUtil.formatMoney(buy) + "</green>" + trend);
            if (sell > 0) lore.add("<gray>Vender (x1):</gray> <yellow>$" + TextUtil.formatMoney(sell) + "</yellow>");
            lore.add("");
            if (buy > 0) {
                lore.add("<green>▶ Click Izq:</green> <white>Comprar x1</white>");
                lore.add("<green>▶ Shift + Izq:</green> <white>Comprar x16</white>");
            }
            if (sell > 0) {
                lore.add("<yellow>▶ Click Der:</yellow> <white>Vender x1</white>");
                lore.add("<yellow>▶ Shift + Der:</yellow> <white>Vender todo</white>");
            }

            inv.setItem(gridSlots[i], new ItemBuilder(item.material())
                .name("<white><bold>" + ShopManager.formatMat(item.material()) + "</bold></white>")
                .loreList(lore)
                .hideFlags()
                .pdc(actionKey, "item:" + item.material().name())
                .build());
        }

        inv.setItem(40, new ItemBuilder(Material.ARROW)
            .name("<gray>« Volver a Categorías</gray>")
            .pdc(actionKey, "back")
            .build());

        player.openInventory(inv);
    }

    private int[] centeredSlots(int count) {
        return switch (count) {
            case 1 -> new int[]{13};
            case 2 -> new int[]{12, 14};
            case 3 -> new int[]{11, 13, 15};
            case 4 -> new int[]{10, 12, 14, 16};
            case 5 -> new int[]{11, 12, 13, 14, 15};
            case 6 -> new int[]{10, 11, 12, 14, 15, 16};
            default -> new int[]{10, 11, 12, 13, 14, 15, 16};
        };
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if (action == null) return;

        if (action.equals("back")) {
            TextUtil.playClick(player);
            openCategories(player);
        } else if (action.equals("quick_sell")) {
            if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
                plugin.getShopManager().sellHand(player);
            } else {
                plugin.getShopManager().sellAll(player);
            }
        } else if (action.startsWith("cat:")) {
            ShopCategory cat = plugin.getShopManager().getCategory(action.substring(4));
            if (cat != null) {
                TextUtil.playClick(player);
                openCategory(player, cat);
            }
        } else if (action.startsWith("item:")) {
            Material mat = Material.matchMaterial(action.substring(5));
            ShopItem item = mat != null ? plugin.getShopManager().getItem(mat) : null;
            if (item == null) return;

            switch (event.getClick()) {
                case LEFT -> plugin.getShopManager().buy(player, item, 1);
                case SHIFT_LEFT -> plugin.getShopManager().buy(player, item, Math.min(16, item.material().getMaxStackSize()));
                case RIGHT -> plugin.getShopManager().sell(player, item, 1);
                case SHIFT_RIGHT -> plugin.getShopManager().sell(player, item, 2304);
                default -> {}
            }
            ShopCategory cat = plugin.getShopManager().getCategory(holder.getCategoryId());
            if (cat != null) openCategory(player, cat); // Refresca precios dinámicos en vivo
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }
}
