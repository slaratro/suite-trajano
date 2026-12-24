package com.slaratro.trajano.kits.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.kits.TrajanoKitsPlugin;
import com.slaratro.trajano.kits.model.KitDefinition;
import com.slaratro.trajano.kits.service.KitManager;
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

public final class KitsMenu implements Listener {

    public static final class KitsHolder implements InventoryHolder {
        public enum Type { MAIN, PREVIEW }
        private final Type type;
        private final String kitId;
        private Inventory inv;

        public KitsHolder(Type type, String kitId) {
            this.type = type;
            this.kitId = kitId;
        }
        public Type getType() { return type; }
        public String getKitId() { return kitId; }
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoKitsPlugin plugin;
    private final NamespacedKey kitKey;

    public KitsMenu(TrajanoKitsPlugin plugin) {
        this.plugin = plugin;
        this.kitKey = new NamespacedKey(plugin, "kit_id");
    }

    public void openMain(Player player) {
        List<KitDefinition> kits = new ArrayList<>(plugin.getKitManager().getAllKits());

        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            List<String> buttons = new ArrayList<>();
            for (KitDefinition k : kits) {
                long rem = plugin.getKitManager().getRemainingCooldownSeconds(player, k);
                String status = rem > 0 ? " (Espera " + KitManager.formatDuration(rem) + ")" : " ✔ DISPONIBLE";
                buttons.add(k.id().toUpperCase() + status);
            }
            boolean sent = BedrockForms.sendSimpleForm(player, "Kits de Trajano", "Selecciona un kit para reclamarlo:", buttons, idx ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < kits.size()) {
                        plugin.getKitManager().claimKit(player, kits.get(idx));
                    }
                })
            );
            if (sent) return;
        }

        KitsHolder holder = new KitsHolder(KitsHolder.Type.MAIN, null);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<gradient:#38bdf8:#818cf8><bold>Kits de Trajano</bold></gradient>"));
        holder.setInv(inv);

        ItemStack bg = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        int slot = 10;
        for (KitDefinition kit : kits) {
            if (slot == 17) break;
            long rem = plugin.getKitManager().getRemainingCooldownSeconds(player, kit);
            boolean ready = rem == 0;
            boolean hasPerm = !kit.requirePermission() || player.hasPermission(kit.permissionNode());

            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + kit.description() + "</gray>");
            lore.add("");
            lore.add("<gray>Cooldown:</gray> <white>" + KitManager.formatDuration(kit.cooldownSeconds()) + "</white>");
            if (!hasPerm) {
                lore.add("<red>✖ Requiere rango o permiso</red>");
            } else if (ready) {
                lore.add("<green>✔ Disponible ahora</green>");
            } else {
                lore.add("<red>⏳ Disponible en: <yellow>" + KitManager.formatDuration(rem) + "</yellow></red>");
            }
            lore.add("");
            lore.add("<yellow>▶ Click Izquierdo:</yellow> <white>Reclamar kit</white>");
            lore.add("<aqua>▶ Click Derecho:</aqua> <white>Ver contenido (Preview)</white>");

            inv.setItem(slot++, new ItemBuilder(kit.icon())
                .name(kit.displayName())
                .loreList(lore)
                .glow(ready && hasPerm)
                .hideFlags()
                .pdc(kitKey, kit.id())
                .build());
        }

        player.openInventory(inv);
    }

    public void openPreview(Player player, KitDefinition kit) {
        KitsHolder holder = new KitsHolder(KitsHolder.Type.PREVIEW, kit.id());
        Inventory inv = Bukkit.createInventory(holder, 36, TextUtil.parse("<aqua><bold>Preview:</bold></aqua> " + kit.displayName()));
        holder.setInv(inv);

        int slot = 0;
        for (ItemStack item : kit.items()) {
            if (slot >= 27) break;
            inv.setItem(slot++, item.clone());
        }

        ItemStack bar = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 27; i < 36; i++) inv.setItem(i, bar);

        inv.setItem(30, new ItemBuilder(Material.ARROW)
            .name("<gray>« Volver a Kits</gray>")
            .pdc(kitKey, "__back")
            .build());

        inv.setItem(32, new ItemBuilder(Material.LIME_DYE)
            .name("<green><bold>✔ Reclamar este Kit</bold></green>")
            .pdc(kitKey, "__claim:" + kit.id())
            .build());

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof KitsHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String val = clicked.getItemMeta().getPersistentDataContainer().get(kitKey, PersistentDataType.STRING);
        if (val == null) return;

        if (val.equals("__back")) {
            TextUtil.playClick(player);
            openMain(player);
            return;
        }
        if (val.startsWith("__claim:")) {
            KitDefinition kit = plugin.getKitManager().getKit(val.substring(8));
            if (kit != null) {
                plugin.getKitManager().claimKit(player, kit);
                player.closeInventory();
            }
            return;
        }

        KitDefinition kit = plugin.getKitManager().getKit(val);
        if (kit == null) return;

        if (holder.getType() == KitsHolder.Type.MAIN) {
            if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
                TextUtil.playClick(player);
                openPreview(player, kit);
            } else {
                plugin.getKitManager().claimKit(player, kit);
                player.closeInventory();
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof KitsHolder) {
            event.setCancelled(true);
        }
    }
}
