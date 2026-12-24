package com.slaratro.trajano.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Constructor fluido de ItemStacks modernos para GUIs Paper 1.21.8.
 */
public final class ItemBuilder {

    private final ItemStack item;
    private final ItemMeta meta;

    public ItemBuilder(Material material) {
        this.item = new ItemStack(material);
        this.meta = item.getItemMeta();
    }

    public ItemBuilder name(String miniMessage) {
        if (meta != null) {
            meta.displayName(TextUtil.parse(miniMessage));
        }
        return this;
    }

    public ItemBuilder lore(String... lines) {
        if (meta != null) {
            List<Component> lore = new ArrayList<>(lines.length);
            for (String line : lines) {
                lore.add(TextUtil.parse(line));
            }
            meta.lore(lore);
        }
        return this;
    }

    public ItemBuilder loreList(List<String> lines) {
        if (meta != null) {
            List<Component> lore = new ArrayList<>(lines.size());
            for (String line : lines) {
                lore.add(TextUtil.parse(line));
            }
            meta.lore(lore);
        }
        return this;
    }

    public ItemBuilder glow(boolean enabled) {
        if (meta != null && enabled) {
            meta.setEnchantmentGlintOverride(true);
        }
        return this;
    }

    public ItemBuilder hideFlags() {
        if (meta != null) {
            meta.addItemFlags(ItemFlag.values());
        }
        return this;
    }

    public ItemBuilder pdc(NamespacedKey key, String value) {
        if (meta != null) {
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        }
        return this;
    }

    public ItemBuilder pdc(NamespacedKey key, int value) {
        if (meta != null) {
            meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, value);
        }
        return this;
    }

    public ItemStack build() {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack filler(Material glassMaterial) {
        ItemStack pane = new ItemStack(glassMaterial);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            meta.setHideTooltip(true);
            pane.setItemMeta(meta);
        }
        return pane;
    }
}
