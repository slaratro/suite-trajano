package com.slaratro.trajano.items.gui;

import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;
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

import java.util.Map;

public final class ItemsCatalogMenu implements Listener {

    public static final class CatalogHolder implements InventoryHolder {
        private Inventory inv;
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoItemsPlugin plugin;
    private final NamespacedKey pickKey;

    public ItemsCatalogMenu(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
        this.pickKey = new NamespacedKey(plugin, "catalog_pick");
    }

    public void open(Player player) {
        boolean isAdmin = player.hasPermission("trajano.items.admin");
        CatalogHolder holder = new CatalogHolder();
        Inventory inv = Bukkit.createInventory(holder, 45, TextUtil.parse("<gradient:#a855f7:#f472b6><bold>Catálogo TrajanoItems</bold></gradient>"));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.PURPLE_STAINED_GLASS_PANE);
        ItemStack inner = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 45; i++) {
            inv.setItem(i, (i < 9 || i >= 36 || i % 9 == 0 || i % 9 == 8) ? border : inner);
        }

        // Fila 1: Armas y Armaduras (slots 11..15)
        CustomItemDef[] gear = {
            CustomItemDef.ESPADA_INFERNAL, CustomItemDef.MARTILLO_THOR, CustomItemDef.BASTON_ENDER,
            CustomItemDef.BOTAS_VIENTO, CustomItemDef.CASCO_MINERO
        };
        int[] gearSlots = {11, 12, 13, 14, 15};
        for (int i = 0; i < gear.length; i++) {
            inv.setItem(gearSlots[i], decorateCatalogItem(gear[i], isAdmin));
        }

        // Fila 2: Muebles 3D (slots 20, 21, 23, 24)
        CustomItemDef[] furn = {
            CustomItemDef.SILLON_REAL, CustomItemDef.MESA_ROBLE, CustomItemDef.LAMPARA_MAGICA, CustomItemDef.COFRE_TESORO
        };
        int[] furnSlots = {20, 21, 23, 24};
        for (int i = 0; i < furn.length; i++) {
            inv.setItem(furnSlots[i], decorateCatalogItem(furn[i], isAdmin));
        }

        inv.setItem(39, new ItemBuilder(Material.BOOK)
            .name("<yellow><bold>😄 Emojis en Chat</bold></yellow>")
            .lore(
                "<gray>Usa <white>:fuego: :corazon: :estrella: :diamante:</white></gray>",
                "<gray><white>:corona: :espada: :rayo: :calavera: :check:</white></gray>",
                "<dark_gray>Ver lista completa: /titems emojis</dark_gray>"
            )
            .build());

        inv.setItem(41, new ItemBuilder(Material.PAINTING)
            .name("<aqua><bold>🎨 Cargar Texturas Custom</bold></aqua>")
            .lore(
                "<gray>Descarga o recarga el Resource Pack</gray>",
                "<gray>oficial de Suite Trajano al instante.</gray>",
                "",
                "<yellow>▶ Click aquí o usa /titems pack</yellow>"
            )
            .build());

        player.openInventory(inv);
    }

    private ItemStack decorateCatalogItem(CustomItemDef def, boolean isAdmin) {
        ItemStack stack = plugin.getRegistry().createItem(def);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null && isAdmin) {
            meta.getPersistentDataContainer().set(pickKey, PersistentDataType.STRING, def.getId());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CatalogHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        if (event.getSlot() == 41) {
            player.closeInventory();
            plugin.getEmojiListener().upgradeInventoryItems(player);
            if (plugin.getEmojiListener().sendPack(player)) {
                TextUtil.send(player, "<aqua>Enviando Resource Pack oficial de Trajano...</aqua>");
            } else {
                TextUtil.send(player, "<red>El Resource Pack no está configurado en config.yml.</red>");
            }
            return;
        }

        if (!player.hasPermission("trajano.items.admin")) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String id = clicked.getItemMeta().getPersistentDataContainer().get(pickKey, PersistentDataType.STRING);
        CustomItemDef def = CustomItemDef.fromId(id);
        if (def == null) return;

        Map<Integer, ItemStack> left = player.getInventory().addItem(plugin.getRegistry().createItem(def));
        for (ItemStack rem : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }
        TextUtil.playOk(player);
        TextUtil.send(player, "<green>Recibiste</green> " + def.getDisplayName());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CatalogHolder) {
            event.setCancelled(true);
        }
    }
}
