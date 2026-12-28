package com.slaratro.trajano.subastas.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.subastas.TrajanoSubastasPlugin;
import com.slaratro.trajano.subastas.model.AuctionListing;
import com.slaratro.trajano.subastas.service.AuctionManager;
import com.slaratro.trajano.subastas.service.AuctionManager.SortMode;
import net.kyori.adventure.text.Component;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class AuctionMenu implements Listener {

    public static final class AhHolder implements InventoryHolder {
        public enum View { BROWSE, MY_LISTINGS, EXPIRED, CONFIRM }
        private final View view;
        private final int page;
        private final SortMode sort;
        private final String query;
        private final long confirmId;
        private Inventory inv;

        public AhHolder(View view, int page, SortMode sort, String query, long confirmId) {
            this.view = view;
            this.page = page;
            this.sort = sort;
            this.query = query;
            this.confirmId = confirmId;
        }
        public View getView() { return view; }
        public int getPage() { return page; }
        public SortMode getSort() { return sort; }
        public String getQuery() { return query; }
        public long getConfirmId() { return confirmId; }
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private static final int PAGE_SIZE = 36;
    private final TrajanoSubastasPlugin plugin;
    private final NamespacedKey actionKey;

    public AuctionMenu(TrajanoSubastasPlugin plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "ah_action");
    }

    public void openBrowse(Player player, int page, SortMode sort, String query) {
        List<AuctionListing> active = plugin.getAuctionManager().getActiveListings(sort, query);

        // Formulario rápido Bedrock si entra a la vista principal
        if (page == 0 && (query == null || query.isEmpty()) && BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            List<String> buttons = new ArrayList<>();
            int shown = Math.min(active.size(), 15);
            for (int i = 0; i < shown; i++) {
                AuctionListing l = active.get(i);
                buttons.add(l.item().getAmount() + "x " + AuctionManager.readableItemName(l.item()) + " — $" + TextUtil.formatMoney(l.price()) + " (" + l.sellerName() + ")");
            }
            if (shown == 0) buttons.add("Sin subastas activas aún (usa /ah vender <precio>)");
            boolean sent = BedrockForms.sendSimpleForm(
                player,
                "Casa de Subastas - Trajano",
                "Subastas activas: " + active.size() + "\nUsa /ah vender <precio> para vender el ítem en mano.",
                buttons,
                idx -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < shown) {
                        plugin.getAuctionManager().buyListing(player, active.get(idx).id());
                    }
                })
            );
            if (sent) return;
        }

        int totalPages = Math.max(1, (int) Math.ceil(active.size() / (double) PAGE_SIZE));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        String titleSuffix = (query != null && !query.isEmpty()) ? " <gray>[" + query + "]</gray>" : "";
        AhHolder holder = new AhHolder(AhHolder.View.BROWSE, safePage, sort, query, -1L);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.parse("<gradient:#fbbf24:#f59e0b><bold>Casa de Subastas</bold></gradient>" + titleSuffix + " <dark_gray>(" + (safePage + 1) + "/" + totalPages + ")</dark_gray>"));
        holder.setInv(inv);

        int start = safePage * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = start + i;
            if (idx >= active.size()) break;
            inv.setItem(i, renderListingItem(active.get(idx), false));
        }

        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 36; i < 54; i++) inv.setItem(i, bar);

        if (safePage > 0) {
            inv.setItem(45, new ItemBuilder(Material.ARROW).name("<yellow>« Página Anterior</yellow>").pdc(actionKey, "prev").build());
        }
        if (safePage < totalPages - 1) {
            inv.setItem(53, new ItemBuilder(Material.ARROW).name("<yellow>Página Siguiente »</yellow>").pdc(actionKey, "next").build());
        }

        int expiredCount = plugin.getAuctionManager().getPlayerListings(player.getUniqueId(), true).size();
        int myCount = plugin.getAuctionManager().getPlayerListings(player.getUniqueId(), false).size();

        inv.setItem(47, new ItemBuilder(Material.CHEST)
            .name("<aqua><bold>📦 Mis Subastas</bold></aqua> <gray>(" + myCount + ")</gray>")
            .lore("<gray>Ver o cancelar tus ítems publicados.</gray>")
            .pdc(actionKey, "my_listings")
            .build());

        inv.setItem(48, new ItemBuilder(Material.HOPPER)
            .name("<gold><bold>↕ Ordenar:</bold></gold> <white>" + sort.getLabel() + "</white>")
            .lore("<yellow>▶ Click para cambiar orden</yellow>")
            .pdc(actionKey, "cycle_sort")
            .build());

        inv.setItem(49, new ItemBuilder(Material.EMERALD)
            .name("<green><bold>¿Cómo vender?</bold></green>")
            .lore(
                "<gray>Sostén el ítem en tu mano y usa:</gray>",
                "<white>/ah vender <precio></white>",
                "",
                "<gray>Buscar:</gray> <white>/ah buscar <nombre></white>",
                "<dark_gray>Conserva encantamientos custom y NBT.</dark_gray>"
            )
            .build());

        inv.setItem(50, new ItemBuilder(expiredCount > 0 ? Material.ENDER_CHEST : Material.BARREL)
            .name("<light_purple><bold>⏳ Expirados / Reclamar</bold></light_purple> <gray>(" + expiredCount + ")</gray>")
            .lore("<gray>Recupera tus ítems vencidos sin perder nada.</gray>")
            .glow(expiredCount > 0)
            .pdc(actionKey, "expired")
            .build());

        inv.setItem(51, new ItemBuilder(Material.SUNFLOWER)
            .name("<yellow>🔄 Actualizar</yellow>")
            .pdc(actionKey, "refresh")
            .build());

        player.openInventory(inv);
    }

    public void openPlayerBin(Player player, boolean expiredOnly) {
        List<AuctionListing> list = plugin.getAuctionManager().getPlayerListings(player.getUniqueId(), expiredOnly);
        AhHolder holder = new AhHolder(expiredOnly ? AhHolder.View.EXPIRED : AhHolder.View.MY_LISTINGS, 0, SortMode.NEWEST, "", -1L);
        String title = expiredOnly ? "<light_purple><bold>Ítems Expirados</bold></light_purple>" : "<aqua><bold>Mis Subastas Activas</bold></aqua>";
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.parse(title));
        holder.setInv(inv);

        for (int i = 0; i < Math.min(list.size(), 45); i++) {
            inv.setItem(i, renderListingItem(list.get(i), true));
        }

        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 45; i < 54; i++) inv.setItem(i, bar);

        inv.setItem(49, new ItemBuilder(Material.ARROW).name("<gray>« Volver a Subastas</gray>").pdc(actionKey, "back_browse").build());
        player.openInventory(inv);
    }

    public void openConfirm(Player player, AuctionListing listing) {
        AhHolder holder = new AhHolder(AhHolder.View.CONFIRM, 0, SortMode.NEWEST, "", listing.id());
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<green><bold>Confirmar Compra</bold></green>"));
        holder.setInv(inv);

        ItemStack bg = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        inv.setItem(11, new ItemBuilder(Material.LIME_WOOL)
            .name("<green><bold>✔ CONFIRMAR COMPRA</bold></green>")
            .lore(
                "<gray>Precio:</gray> <green>$" + TextUtil.formatMoney(listing.price()) + "</green>",
                "<gray>Vendedor:</gray> <yellow>" + listing.sellerName() + "</yellow>"
            )
            .pdc(actionKey, "confirm_buy:" + listing.id())
            .build());

        inv.setItem(13, listing.item().clone());

        inv.setItem(15, new ItemBuilder(Material.RED_WOOL)
            .name("<red><bold>✖ CANCELAR</bold></red>")
            .pdc(actionKey, "back_browse")
            .build());

        player.openInventory(inv);
    }

    private ItemStack renderListingItem(AuctionListing listing, boolean ownerMode) {
        ItemStack display = listing.item().clone();
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            lore.add(Component.empty());
            lore.add(TextUtil.parse("<dark_gray>────────────────────</dark_gray>"));
            lore.add(TextUtil.parse("<gray>Precio:</gray> <green><bold>$" + TextUtil.formatMoney(listing.price()) + "</bold></green>"));
            lore.add(TextUtil.parse("<gray>Vendedor:</gray> <yellow>" + listing.sellerName() + "</yellow>"));
            if (!listing.expiredBin()) {
                lore.add(TextUtil.parse("<gray>Expira en:</gray> <white>" + AuctionManager.formatRemaining(listing.expiresAtMs()) + "</white>"));
            }
            lore.add(Component.empty());
            lore.add(TextUtil.parse(ownerMode ? "<red>▶ Click para retirar y devolver a tu inventario</red>" : "<yellow>▶ Click para comprar</yellow>"));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, (ownerMode ? "claim:" : "buy:") + listing.id());
            display.setItemMeta(meta);
        }
        return display;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof AhHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if (action == null) return;

        if (action.equals("prev")) {
            TextUtil.playClick(player);
            openBrowse(player, holder.getPage() - 1, holder.getSort(), holder.getQuery());
        } else if (action.equals("next")) {
            TextUtil.playClick(player);
            openBrowse(player, holder.getPage() + 1, holder.getSort(), holder.getQuery());
        } else if (action.equals("cycle_sort")) {
            TextUtil.playClick(player);
            openBrowse(player, 0, holder.getSort().next(), holder.getQuery());
        } else if (action.equals("refresh") || action.equals("back_browse")) {
            TextUtil.playClick(player);
            openBrowse(player, holder.getPage(), holder.getSort(), holder.getQuery());
        } else if (action.equals("my_listings")) {
            TextUtil.playClick(player);
            openPlayerBin(player, false);
        } else if (action.equals("expired")) {
            TextUtil.playClick(player);
            openPlayerBin(player, true);
        } else if (action.startsWith("buy:")) {
            long id = Long.parseLong(action.substring(4));
            AuctionListing listing = plugin.getAuctionManager().getById(id);
            if (listing == null) {
                openBrowse(player, holder.getPage(), holder.getSort(), holder.getQuery());
                return;
            }
            if (listing.sellerUuid().equals(player.getUniqueId())) {
                plugin.getAuctionManager().cancelOrClaim(player, id);
                openBrowse(player, holder.getPage(), holder.getSort(), holder.getQuery());
                return;
            }
            TextUtil.playClick(player);
            openConfirm(player, listing);
        } else if (action.startsWith("confirm_buy:")) {
            long id = Long.parseLong(action.substring(12));
            plugin.getAuctionManager().buyListing(player, id);
            player.closeInventory();
        } else if (action.startsWith("claim:")) {
            long id = Long.parseLong(action.substring(6));
            plugin.getAuctionManager().cancelOrClaim(player, id);
            openPlayerBin(player, holder.getView() == AhHolder.View.EXPIRED);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AhHolder) {
            event.setCancelled(true);
        }
    }
}
