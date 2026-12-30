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

/**
 * Menús modernos centrados y paginados para TrajanoTienda (hasta 21 categorías,
 * 36 productos por página, buscador integrado y formularios nativos Bedrock).
 */
public final class ShopMenu implements Listener {

    public static final class ShopHolder implements InventoryHolder {
        public enum View { CATEGORIES, CATEGORY_ITEMS, SEARCH_RESULTS }
        private final View view;
        private final String key; // categoryId o searchQuery
        private final int page;
        private Inventory inv;

        public ShopHolder(View view, String key, int page) {
            this.view = view;
            this.key = key;
            this.page = page;
        }
        public View getView() { return view; }
        public String getKey() { return key; }
        public int getPage() { return page; }
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private static final int ITEMS_PER_PAGE = 36;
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
            for (ShopCategory c : cats) {
                buttons.add(c.id().toUpperCase() + " (" + c.items().size() + ")");
            }
            buttons.add("💰 Vender Mano (/vender mano)");
            buttons.add("💰 Vender Todo (/vender todo)");
            boolean sent = BedrockForms.sendSimpleForm(
                player,
                "Tienda Trajano (" + plugin.getShopManager().getTotalProducts() + " ítems)",
                "Saldo: $" + TextUtil.formatMoney(plugin.getEconomy().getBalance(player))
                    + "\nTip: Usa /tienda buscar <nombre> para encontrar rápido.",
                buttons,
                idx -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < cats.size()) {
                        openCategory(player, cats.get(idx), 0);
                    } else if (idx == cats.size()) {
                        plugin.getShopManager().sellHand(player);
                    } else if (idx == cats.size() + 1) {
                        plugin.getShopManager().sellAll(player);
                    }
                })
            );
            if (sent) return;
        }

        int rows = cats.size() > 14 ? 6 : 5;
        int size = rows * 9;
        ShopHolder holder = new ShopHolder(ShopHolder.View.CATEGORIES, "", 0);
        Inventory inv = Bukkit.createInventory(holder, size, TextUtil.parse("<gradient:#34d399:#10b981><bold>Tienda de Trajano</bold></gradient>"));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        int bottomStart = size - 9;
        for (int i = 0; i < bottomStart; i++) inv.setItem(i, border);
        for (int i = bottomStart; i < size; i++) inv.setItem(i, bar);

        // Encabezado centrado (slot 4)
        inv.setItem(4, new ItemBuilder(Material.EMERALD)
            .name("<green><bold>✦ Mercado General Trajano</bold></green>")
            .lore(
                "<gray>Tu saldo:</gray> <green>$" + TextUtil.formatMoney(plugin.getEconomy().getBalance(player)) + "</green>",
                "<gray>Catálogo total:</gray> <yellow>" + plugin.getShopManager().getTotalProducts() + " ítems y bloques</yellow>",
                "",
                "<dark_gray>Precios dinámicos activos por oferta y demanda.</dark_gray>"
            )
            .glow(true)
            .build());

        // Colocar categorías centradas por filas de hasta 7 ítems (filas 1, 2 y 3)
        int maxCats = rows == 6 ? 21 : 14;
        int totalCats = Math.min(cats.size(), maxCats);
        int idx = 0;
        for (int row = 1; row <= (rows == 6 ? 3 : 2) && idx < totalCats; row++) {
            int remaining = totalCats - idx;
            int inRow = Math.min(7, remaining);
            int[] cols = centeredColumns(inRow);
            for (int col : cols) {
                ShopCategory c = cats.get(idx++);
                inv.setItem(row * 9 + col, new ItemBuilder(c.icon())
                    .name(c.displayName())
                    .lore(
                        "<gray>" + c.description() + "</gray>",
                        "<dark_gray>" + c.items().size() + " productos disponibles</dark_gray>",
                        "",
                        "<yellow>▶ Click para explorar</yellow>"
                    )
                    .hideFlags()
                    .pdc(actionKey, "cat:" + c.id())
                    .build());
            }
        }

        // Barra inferior
        inv.setItem(bottomStart + 2, new ItemBuilder(Material.SPYGLASS)
            .name("<aqua><bold>🔍 Buscador Rápido</bold></aqua>")
            .lore(
                "<gray>Encuentra cualquier bloque o ítem al instante:</gray>",
                "<white>/tienda buscar <nombre></white>",
                "<dark_gray>Ejemplo: /tienda buscar copper</dark_gray>"
            )
            .build());

        inv.setItem(bottomStart + 4, new ItemBuilder(Material.GOLD_INGOT)
            .name("<gold><bold>💰 Venta Rápida</bold></gold>")
            .lore(
                "<yellow>▶ Click Izquierdo:</yellow> <white>Vender todo el inventario</white>",
                "<aqua>▶ Click Derecho:</aqua> <white>Vender ítem en mano</white>"
            )
            .pdc(actionKey, "quick_sell")
            .build());

        inv.setItem(bottomStart + 6, new ItemBuilder(Material.CLOCK)
            .name("<light_purple><bold>📈 Economía Dinámica</bold></light_purple>")
            .lore(
                "<gray>Los precios fluctúan entre</gray> <green>-25%</green> <gray>y</gray> <red>+35%</red>",
                "<gray>según lo que compran y venden los jugadores.</gray>"
            )
            .build());

        player.openInventory(inv);
    }

    public void openCategory(Player player, ShopCategory cat, int page) {
        openItemGrid(player, ShopHolder.View.CATEGORY_ITEMS, cat.id(), cat.displayName(), cat.items(), page);
    }

    public void openSearch(Player player, String query, int page) {
        List<ShopItem> matches = plugin.getShopManager().searchItems(query);
        if (matches.isEmpty()) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No se encontraron productos para <white>" + query + "</white>.</red>");
            return;
        }
        openItemGrid(player, ShopHolder.View.SEARCH_RESULTS, query, "<aqua><bold>Buscar:</bold></aqua> <white>" + query + "</white>", matches, page);
    }

    private void openItemGrid(Player player, ShopHolder.View view, String key, String titleMini, List<ShopItem> items, int page) {
        int totalPages = Math.max(1, (int) Math.ceil(items.size() / (double) ITEMS_PER_PAGE));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            int perPage = 16;
            int bPages = Math.max(1, (int) Math.ceil(items.size() / (double) perPage));
            int bPage = Math.max(0, Math.min(page, bPages - 1));
            int start = bPage * perPage;
            int end = Math.min(items.size(), start + perPage);
            List<ShopItem> slice = items.subList(start, end);

            List<String> buttons = new ArrayList<>();
            for (ShopItem it : slice) {
                double buy = plugin.getShopManager().getBuyPrice(it);
                double sell = plugin.getShopManager().getSellPrice(it);
                buttons.add(ShopManager.formatMat(it.material()) + " | C:$" + TextUtil.formatMoney(buy) + " V:$" + TextUtil.formatMoney(sell));
            }
            if (bPage > 0) buttons.add("« Página Anterior");
            if (bPage < bPages - 1) buttons.add("Página Siguiente »");
            buttons.add("« Volver a Categorías");

            boolean sent = BedrockForms.sendSimpleForm(
                player,
                key.toUpperCase() + " (" + (bPage + 1) + "/" + bPages + ")",
                "Saldo: $" + TextUtil.formatMoney(plugin.getEconomy().getBalance(player)) + "\nToca un producto para comprar x1 (o usa /vender).",
                buttons,
                idx -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx < slice.size()) {
                        plugin.getShopManager().buy(player, slice.get(idx), 1);
                        openItemGrid(player, view, key, titleMini, items, bPage);
                    } else {
                        int offset = idx - slice.size();
                        if (bPage > 0 && offset == 0) {
                            openItemGrid(player, view, key, titleMini, items, bPage - 1);
                        } else if ((bPage > 0 ? offset == 1 : offset == 0) && bPage < bPages - 1) {
                            openItemGrid(player, view, key, titleMini, items, bPage + 1);
                        } else {
                            openCategories(player);
                        }
                    }
                })
            );
            if (sent) return;
        }

        ShopHolder holder = new ShopHolder(view, key, safePage);
        String pageTag = totalPages > 1 ? " <dark_gray>(" + (safePage + 1) + "/" + totalPages + ")</dark_gray>" : "";
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.parse(titleMini + pageTag));
        holder.setInv(inv);

        int start = safePage * ITEMS_PER_PAGE;
        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= items.size()) break;
            ShopItem item = items.get(idx);
            double buy = plugin.getShopManager().getBuyPrice(item);
            double sell = plugin.getShopManager().getSellPrice(item);
            double mult = plugin.getShopManager().getMultiplier(item.material());
            String trend = mult > 1.03 ? " <red>▲</red>" : (mult < 0.97 ? " <green>▼</green>" : "");
            int stackSize = item.material().getMaxStackSize();

            List<String> lore = new ArrayList<>();
            if (buy > 0) lore.add("<gray>Comprar (x1):</gray> <green>$" + TextUtil.formatMoney(buy) + "</green>" + trend);
            if (sell > 0) lore.add("<gray>Vender (x1):</gray> <yellow>$" + TextUtil.formatMoney(sell) + "</yellow>");
            lore.add("");
            if (buy > 0) {
                lore.add("<green>▶ Click Izq:</green> <white>Comprar x1</white>");
                if (stackSize > 1) {
                    lore.add("<green>▶ Shift + Izq:</green> <white>Comprar x" + stackSize + "</white>");
                }
            }
            if (sell > 0) {
                lore.add("<yellow>▶ Click Der:</yellow> <white>Vender x1</white>");
                lore.add("<yellow>▶ Shift + Der:</yellow> <white>Vender todo</white>");
            }

            inv.setItem(i, new ItemBuilder(item.material())
                .name("<white><bold>" + ShopManager.formatMat(item.material()) + "</bold></white>")
                .loreList(lore)
                .hideFlags()
                .pdc(actionKey, "item:" + item.material().name())
                .build());
        }

        ItemStack sep = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 36; i < 45; i++) inv.setItem(i, sep);
        for (int i = 45; i < 54; i++) inv.setItem(i, bar);

        if (safePage > 0) {
            inv.setItem(45, new ItemBuilder(Material.ARROW)
                .name("<yellow>« Página Anterior</yellow>")
                .pdc(actionKey, "prev")
                .build());
        }
        if (safePage < totalPages - 1) {
            inv.setItem(53, new ItemBuilder(Material.ARROW)
                .name("<yellow>Página Siguiente »</yellow>")
                .pdc(actionKey, "next")
                .build());
        }

        inv.setItem(48, new ItemBuilder(Material.BARRIER)
            .name("<gray>« Volver a Categorías</gray>")
            .pdc(actionKey, "back")
            .build());

        inv.setItem(49, new ItemBuilder(Material.PAPER)
            .name("<aqua>Página <white>" + (safePage + 1) + "</white> / <white>" + totalPages + "</white></aqua>")
            .lore(
                "<gray>Saldo:</gray> <green>$" + TextUtil.formatMoney(plugin.getEconomy().getBalance(player)) + "</green>",
                "<gray>Mostrando:</gray> <white>" + items.size() + " productos</white>"
            )
            .build());

        inv.setItem(50, new ItemBuilder(Material.GOLD_INGOT)
            .name("<gold><bold>💰 Venta Rápida</bold></gold>")
            .lore(
                "<yellow>▶ Click Izq:</yellow> <white>Vender todo</white>",
                "<aqua>▶ Click Der:</aqua> <white>Vender mano</white>"
            )
            .pdc(actionKey, "quick_sell")
            .build());

        player.openInventory(inv);
    }

    private int[] centeredColumns(int count) {
        return switch (count) {
            case 1 -> new int[]{4};
            case 2 -> new int[]{3, 5};
            case 3 -> new int[]{2, 4, 6};
            case 4 -> new int[]{1, 3, 5, 7};
            case 5 -> new int[]{2, 3, 4, 5, 6};
            case 6 -> new int[]{1, 2, 3, 5, 6, 7};
            default -> new int[]{1, 2, 3, 4, 5, 6, 7};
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
            reopenCurrent(player, holder, holder.getPage());
        } else if (action.equals("prev")) {
            TextUtil.playClick(player);
            reopenCurrent(player, holder, holder.getPage() - 1);
        } else if (action.equals("next")) {
            TextUtil.playClick(player);
            reopenCurrent(player, holder, holder.getPage() + 1);
        } else if (action.startsWith("cat:")) {
            ShopCategory cat = plugin.getShopManager().getCategory(action.substring(4));
            if (cat != null) {
                TextUtil.playClick(player);
                openCategory(player, cat, 0);
            }
        } else if (action.startsWith("item:")) {
            Material mat = Material.matchMaterial(action.substring(5));
            ShopItem item = mat != null ? plugin.getShopManager().getItem(mat) : null;
            if (item == null) return;

            switch (event.getClick()) {
                case LEFT -> plugin.getShopManager().buy(player, item, 1);
                case SHIFT_LEFT -> plugin.getShopManager().buy(player, item, item.material().getMaxStackSize());
                case RIGHT -> plugin.getShopManager().sell(player, item, 1);
                case SHIFT_RIGHT -> plugin.getShopManager().sell(player, item, 2304);
                default -> {}
            }
            reopenCurrent(player, holder, holder.getPage());
        }
    }

    private void reopenCurrent(Player player, ShopHolder holder, int page) {
        if (holder.getView() == ShopHolder.View.CATEGORY_ITEMS) {
            ShopCategory cat = plugin.getShopManager().getCategory(holder.getKey());
            if (cat != null) openCategory(player, cat, page);
        } else if (holder.getView() == ShopHolder.View.SEARCH_RESULTS) {
            openSearch(player, holder.getKey(), page);
        } else {
            openCategories(player);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }
}
