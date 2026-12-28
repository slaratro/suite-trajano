package com.slaratro.trajano.eventos.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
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

/**
 * Menú de Racha de 7 Días perfectamente centrado (slots 10..16) + formulario Bedrock.
 */
public final class DailyStreakMenu implements Listener {

    public static final class StreakHolder implements InventoryHolder {
        private Inventory inv;
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoEventosPlugin plugin;
    private final NamespacedKey actionKey;

    public DailyStreakMenu(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, "daily_action");
    }

    public void open(Player player) {
        boolean canClaim = plugin.getStreakService().canClaimToday(player.getUniqueId());
        int targetDay = plugin.getStreakService().getNextClaimableDay(player.getUniqueId());

        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            String status = canClaim
                ? "¡Tienes disponible la recompensa del Día " + targetDay + "!"
                : "Ya reclamaste el Día " + targetDay + ". ¡Vuelve mañana para seguir tu racha!";
            List<String> buttons = canClaim
                ? List.of("🎁 Reclamar Recompensa Día " + targetDay, "Cerrar")
                : List.of("Entendido");
            boolean sent = BedrockForms.sendSimpleForm(player, "Racha Diaria - Trajano", status, buttons, idx -> {
                if (canClaim && idx == 0) {
                    Bukkit.getScheduler().runTask(plugin, () -> plugin.getStreakService().claim(player));
                }
            });
            if (sent) return;
        }

        StreakHolder holder = new StreakHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<gradient:#fbbf24:#f97316><bold>Racha Diaria (7 Días)</bold></gradient>"));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, border);

        // 7 días perfectamente centrados en la fila del medio (slots 10..16)
        for (int day = 1; day <= 7; day++) {
            int slot = 9 + day;
            ConfigurationSection sec = plugin.getConfig().getConfigurationSection("daily-streak.days." + day);
            double money = sec != null ? sec.getDouble("money", 150.0 * day) : 150.0 * day;
            int xp = sec != null ? sec.getInt("xp-levels", day + 1) : day + 1;
            String itemName = sec != null ? sec.getString("item", "GOLDEN_APPLE") : "GOLDEN_APPLE";
            int amt = sec != null ? sec.getInt("amount", 1) : 1;
            boolean hasBook = sec != null && sec.getBoolean("enchant-book", day == 7);

            boolean claimed = (!canClaim && day <= targetDay) || (canClaim && day < targetDay);
            boolean claimableNow = canClaim && day == targetDay;

            Material icon = claimed ? Material.LIME_STAINED_GLASS_PANE
                : (claimableNow ? (day == 7 ? Material.ENDER_CHEST : Material.CHEST_MINECART) : Material.MINECART);

            List<String> lore = new ArrayList<>();
            lore.add("<gray>Dinero:</gray> <green>$" + TextUtil.formatMoney(money) + "</green>");
            lore.add("<gray>Experiencia:</gray> <aqua>+" + xp + " niveles</aqua>");
            lore.add("<gray>Objeto:</gray> <white>" + amt + "x " + itemName.replace("_", " ") + "</white>");
            if (hasBook) {
                lore.add("<light_purple><bold>+ 1 Libro Encantado Custom</bold></light_purple>");
            }
            lore.add("");
            if (claimed) {
                lore.add("<green>✔ Ya reclamado</green>");
            } else if (claimableNow) {
                lore.add("<yellow><bold>▶ CLICK PARA RECLAMAR HOY</bold></yellow>");
            } else {
                lore.add("<dark_gray>🔒 Conéctate días seguidos para desbloquear</dark_gray>");
            }

            inv.setItem(slot, new ItemBuilder(icon)
                .name((claimableNow ? "<gold><bold>★ Día " + day + "</bold></gold>" : (claimed ? "<green>✔ Día " + day + "</green>" : "<gray>Día " + day + "</gray>")))
                .loreList(lore)
                .glow(claimableNow)
                .hideFlags()
                .pdc(actionKey, claimableNow ? "claim" : "noop")
                .build());
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof StreakHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if ("claim".equals(action)) {
            if (plugin.getStreakService().claim(player)) {
                open(player);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof StreakHolder) {
            event.setCancelled(true);
        }
    }
}
