package com.slaratro.trajano.enchants.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.enchants.TrajanoEnchantsPlugin;
import com.slaratro.trajano.enchants.model.CustomEnchantType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Gestiona lectura/escritura de encantamientos personalizados en PersistentDataContainer
 * y renderizado limpio del lore (100% visible en Java y Bedrock/Geyser).
 */
public final class EnchantManager {

    private static final String LORE_MARKER = "✦ ";
    private final TrajanoEnchantsPlugin plugin;
    private final Map<CustomEnchantType, NamespacedKey> keys = new EnumMap<>(CustomEnchantType.class);

    public EnchantManager(TrajanoEnchantsPlugin plugin) {
        this.plugin = plugin;
        for (CustomEnchantType type : CustomEnchantType.values()) {
            keys.put(type, new NamespacedKey(plugin, "enchant_" + type.getId()));
        }
    }

    public boolean isEnabled(CustomEnchantType type) {
        return plugin.getConfig().getBoolean("enchants." + type.getId() + ".enabled", true);
    }

    public double getPrice(CustomEnchantType type) {
        return plugin.getConfig().getDouble("enchants." + type.getId() + ".price", 2000.0);
    }

    public int getLevel(ItemStack item, CustomEnchantType type) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return 0;
        return item.getItemMeta().getPersistentDataContainer()
            .getOrDefault(keys.get(type), PersistentDataType.INTEGER, 0);
    }

    public Map<CustomEnchantType, Integer> getEnchants(ItemStack item) {
        Map<CustomEnchantType, Integer> map = new EnumMap<>(CustomEnchantType.class);
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return map;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        for (CustomEnchantType type : CustomEnchantType.values()) {
            int lvl = pdc.getOrDefault(keys.get(type), PersistentDataType.INTEGER, 0);
            if (lvl > 0) {
                map.put(type, lvl);
            }
        }
        return map;
    }

    public ItemStack applyEnchant(ItemStack item, CustomEnchantType type, int level) {
        if (item == null || item.getType() == Material.AIR) return item;
        int clamped = Math.max(1, Math.min(level, type.getMaxLevel()));

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.getPersistentDataContainer().set(keys.get(type), PersistentDataType.INTEGER, clamped);
        meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);

        refreshLore(item);
        return item;
    }

    public ItemStack createBook(CustomEnchantType type, int level) {
        int clamped = Math.max(1, Math.min(level, type.getMaxLevel()));
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            String roman = type.getMaxLevel() > 1 ? " " + TextUtil.toRoman(clamped) : "";
            meta.displayName(TextUtil.parse("<gradient:#a855f7:#38bdf8><bold>Libro Encantado</bold></gradient>"));
            meta.getPersistentDataContainer().set(keys.get(type), PersistentDataType.INTEGER, clamped);
            meta.setEnchantmentGlintOverride(true);
            List<Component> lore = new ArrayList<>();
            lore.add(TextUtil.parse(type.getColorTag() + LORE_MARKER + type.getDisplayName() + roman));
            lore.add(Component.empty());
            lore.add(TextUtil.parse("<gray>" + type.getDescription() + "</gray>"));
            lore.add(TextUtil.parse("<gray>Aplica en:</gray> <white>" + type.getTargetLabel() + "</white>"));
            lore.add(TextUtil.parse("<dark_gray>Combínalo con tu herramienta en un Yunque.</dark_gray>"));
            lore.add(TextUtil.parse("<dark_gray>Tip: Mantén Shift al usar para pausar el efecto.</dark_gray>"));
            meta.lore(lore);
            book.setItemMeta(meta);
        }
        return book;
    }

    public void refreshLore(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        Map<CustomEnchantType, Integer> enchants = getEnchants(item);
        List<Component> existing = meta.lore();
        List<Component> preserved = new ArrayList<>();

        if (existing != null) {
            PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
            for (Component line : existing) {
                String text = plain.serialize(line);
                if (!text.startsWith(LORE_MARKER)) {
                    preserved.add(line);
                }
            }
        }

        List<Component> finalLore = new ArrayList<>();
        for (Map.Entry<CustomEnchantType, Integer> entry : enchants.entrySet()) {
            CustomEnchantType t = entry.getKey();
            int lvl = entry.getValue();
            String roman = t.getMaxLevel() > 1 ? " " + TextUtil.toRoman(lvl) : "";
            finalLore.add(TextUtil.parse(t.getColorTag() + LORE_MARKER + t.getDisplayName() + roman));
        }
        finalLore.addAll(preserved);

        meta.lore(finalLore);
        item.setItemMeta(meta);
    }
}
