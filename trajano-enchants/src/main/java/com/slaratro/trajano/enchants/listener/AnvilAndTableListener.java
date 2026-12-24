package com.slaratro.trajano.enchants.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.enchants.TrajanoEnchantsPlugin;
import com.slaratro.trajano.enchants.model.CustomEnchantType;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Integra los encantamientos personalizados con el Yunque vanilla y la Mesa de Encantamientos.
 */
public final class AnvilAndTableListener implements Listener {

    private final TrajanoEnchantsPlugin plugin;

    public AnvilAndTableListener(TrajanoEnchantsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilInventory inv = event.getInventory();
        ItemStack first = inv.getFirstItem();
        ItemStack second = inv.getSecondItem();
        if (first == null || second == null) return;

        Map<CustomEnchantType, Integer> firstEnchants = plugin.getEnchantManager().getEnchants(first);
        Map<CustomEnchantType, Integer> secondEnchants = plugin.getEnchantManager().getEnchants(second);
        if (firstEnchants.isEmpty() && secondEnchants.isEmpty()) return;

        boolean firstIsBook = first.getType() == Material.ENCHANTED_BOOK;
        boolean secondIsBook = second.getType() == Material.ENCHANTED_BOOK;

        // Solo permitir Libro+Libro, Herramienta+Libro o Herramienta+MismaHerramienta
        if (!firstIsBook && !secondIsBook && first.getType() != second.getType()) {
            return;
        }

        ItemStack result = event.getResult() != null ? event.getResult().clone() : first.clone();
        boolean changed = false;
        int addedLevels = 0;

        for (Map.Entry<CustomEnchantType, Integer> entry : secondEnchants.entrySet()) {
            CustomEnchantType type = entry.getKey();
            int rightLevel = entry.getValue();
            if (!plugin.getEnchantManager().isEnabled(type)) continue;
            if (!firstIsBook && !type.canApplyTo(first.getType())) continue;

            int leftLevel = firstEnchants.getOrDefault(type, 0);
            int targetLevel;
            if (leftLevel == rightLevel && leftLevel < type.getMaxLevel()) {
                targetLevel = leftLevel + 1; // Combinar I + I -> II
            } else {
                targetLevel = Math.max(leftLevel, rightLevel);
            }

            if (targetLevel > leftLevel) {
                if (firstIsBook) {
                    result = plugin.getEnchantManager().createBook(type, targetLevel);
                } else {
                    plugin.getEnchantManager().applyEnchant(result, type, targetLevel);
                }
                addedLevels += targetLevel;
                changed = true;
            }
        }

        // Asegurar que si había encantamientos custom en el primer item, se conserven en el resultado vanilla
        if (!firstEnchants.isEmpty() && !firstIsBook) {
            for (Map.Entry<CustomEnchantType, Integer> e : firstEnchants.entrySet()) {
                if (plugin.getEnchantManager().getLevel(result, e.getKey()) < e.getValue()) {
                    plugin.getEnchantManager().applyEnchant(result, e.getKey(), e.getValue());
                    changed = true;
                }
            }
        }

        if (changed) {
            int costPerLvl = plugin.getConfig().getInt("general.anvil-xp-cost-per-level", 4);
            int baseCost = Math.max(inv.getRepairCost(), 1);
            inv.setRepairCost(Math.min(39, baseCost + (addedLevels * costPerLvl)));
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchantTable(EnchantItemEvent event) {
        if (event.getExpLevelCost() < 25) return;

        double chance = plugin.getConfig().getDouble("general.enchant-table-bonus-chance", 0.22);
        if (ThreadLocalRandom.current().nextDouble() > chance) return;

        Material mat = event.getItem().getType();
        List<CustomEnchantType> eligible = new ArrayList<>();
        for (CustomEnchantType type : CustomEnchantType.values()) {
            if (plugin.getEnchantManager().isEnabled(type) && type.canApplyTo(mat)) {
                eligible.add(type);
            }
        }
        if (eligible.isEmpty()) return;

        CustomEnchantType chosen = eligible.get(ThreadLocalRandom.current().nextInt(eligible.size()));
        plugin.getEnchantManager().applyEnchant(event.getItem(), chosen, 1);
        TextUtil.playLevelUp(event.getEnchanter());
        TextUtil.send(
            event.getEnchanter(),
            "<light_purple><bold>✨ ¡ENCANTAMIENTO EXTRA!</bold></light_purple> <gray>Tu objeto recibió</gray> "
                + chosen.getColorTag() + chosen.getDisplayName() + (chosen.getMaxLevel() > 1 ? " I" : "")
        );
    }
}
