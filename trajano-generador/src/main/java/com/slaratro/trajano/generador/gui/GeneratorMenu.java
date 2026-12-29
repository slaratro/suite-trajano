package com.slaratro.trajano.generador.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.generador.TrajanoGeneradorPlugin;
import com.slaratro.trajano.generador.service.GeneratorTableService;
import com.slaratro.trajano.generador.service.GeneratorTableService.DropEntry;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Menú informativo centrado que muestra las probabilidades exactas de cada mineral
 * y bloque de mineral del generador de cobblestone/stone en el mundo actual.
 */
public final class GeneratorMenu implements Listener {

    public static final class GenHolder implements InventoryHolder {
        private Inventory inv;
        void setInv(Inventory inv) { this.inv = inv; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final TrajanoGeneradorPlugin plugin;

    public GeneratorMenu(TrajanoGeneradorPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        String worldName = player.getWorld().getName();
        List<DropEntry> entries = plugin.getTableService().getEntriesForWorld(worldName);

        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            StringBuilder sb = new StringBuilder("Probabilidades en este mundo (" + worldName + "):\n\n");
            for (DropEntry e : entries) {
                sb.append("• ").append(formatName(e.material())).append(": ")
                    .append(String.format("%.2f%%", e.percent())).append("\n");
            }
            boolean sent = BedrockForms.sendSimpleForm(
                player,
                "Generador de Minerales - Trajano",
                sb.toString(),
                List.of("Entendido"),
                idx -> {}
            );
            if (sent) return;
        }

        GenHolder holder = new GenHolder();
        Inventory inv = Bukkit.createInventory(holder, 45, TextUtil.parse("<gradient:#fbbf24:#f97316><bold>Generador de Minerales</bold></gradient>"));
        holder.setInv(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack inner = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 45; i++) {
            inv.setItem(i, (i < 9 || i >= 36 || i % 9 == 0 || i % 9 == 8) ? border : inner);
        }

        inv.setItem(4, new ItemBuilder(Material.LAVA_BUCKET)
            .name("<gold><bold>⛏ Generador Cobblestone / Stone</bold></gold>")
            .lore(
                "<gray>Al mezclar <red>Lava</red> + <aqua>Agua</aqua>, tu generador</gray>",
                "<gray>tiene probabilidad de crear minerales</gray>",
                "<gray>y hasta <gold>bloques completos de mineral</gold>!</gray>",
                "",
                "<gray>Mundo actual:</gray> <white>" + worldName + "</white>"
            )
            .glow(true)
            .build());

        int[] gridSlots = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
        };

        for (int i = 0; i < Math.min(entries.size(), gridSlots.length); i++) {
            DropEntry e = entries.get(i);
            boolean rare = GeneratorTableService.isRareMaterial(e.material());
            boolean fullBlock = GeneratorTableService.isFullMineralBlock(e.material());
            String tierTag = fullBlock ? "<gradient:#f472b6:#fbbf24><bold>★ BLOQUE DE MINERAL</bold></gradient>"
                : (rare ? "<aqua><bold>✦ MINERAL RARO</bold></aqua>" : "<gray>Bloque estándar</gray>");

            inv.setItem(gridSlots[i], new ItemBuilder(e.material())
                .name((fullBlock ? "<gold><bold>" : (rare ? "<aqua><bold>" : "<white>")) + formatName(e.material()))
                .lore(
                    tierTag,
                    "",
                    "<gray>Probabilidad:</gray> <yellow><bold>" + String.format("%.2f%%", e.percent()) + "</bold></yellow>"
                )
                .glow(fullBlock)
                .hideFlags()
                .build());
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof GenHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof GenHolder) {
            event.setCancelled(true);
        }
    }

    private String formatName(Material mat) {
        String raw = mat.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }
}
