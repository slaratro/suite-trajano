package com.slaratro.trajano.items.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Construye ítems custom con PDC + ItemModel 1.21.4+/26.3 + Equippable custom
 * y registra sus recetas de crafteo en mesa vanilla.
 */
public final class CustomItemRegistry {

    public static final String NAMESPACE = "trajano";

    private final TrajanoItemsPlugin plugin;
    private final NamespacedKey itemKey;
    private final List<NamespacedKey> registeredRecipes = new ArrayList<>();

    public CustomItemRegistry(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "custom_item_id");
    }

    public ItemStack createItem(CustomItemDef def) {
        ItemStack stack = new ItemStack(def.getBaseMaterial());
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.parse(def.getDisplayName()));
            List<Component> lore = new ArrayList<>();
            for (String line : def.getLore()) lore.add(TextUtil.parse(line));
            meta.lore(lore);
            meta.setCustomModelData(def.getCustomModelData());
            applyVisualComponents(meta, def);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, def.getId());
            meta.setEnchantmentGlintOverride(true);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

            if (def == CustomItemDef.ESPADA_INFERNAL) {
                meta.addEnchant(Enchantment.FIRE_ASPECT, 2, true);
                meta.addEnchant(Enchantment.SHARPNESS, 4, true);
            } else if (def == CustomItemDef.MARTILLO_THOR) {
                meta.addEnchant(Enchantment.SHARPNESS, 4, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            } else if (def == CustomItemDef.BOTAS_VIENTO) {
                meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            } else if (def == CustomItemDef.CASCO_MINERO) {
                meta.setUnbreakable(true);
                meta.addEnchant(Enchantment.PROTECTION, 3, true);
            }

            stack.setItemMeta(meta);
        }
        return stack;
    }

    /**
     * Aplica el componente moderno minecraft:item_model (1.21.4+ / 26.3) y,
     * en armaduras custom, el modelo de equipamiento 3D sobre el jugador.
     */
    private void applyVisualComponents(ItemMeta meta, CustomItemDef def) {
        meta.setItemModel(new NamespacedKey(NAMESPACE, def.getId()));

        if (def == CustomItemDef.BOTAS_VIENTO) {
            EquippableComponent eq = meta.getEquippable();
            eq.setSlot(EquipmentSlot.FEET);
            eq.setModel(new NamespacedKey(NAMESPACE, "viento"));
            meta.setEquippable(eq);
        } else if (def == CustomItemDef.CASCO_MINERO) {
            EquippableComponent eq = meta.getEquippable();
            eq.setSlot(EquipmentSlot.HEAD);
            eq.setModel(new NamespacedKey(NAMESPACE, "minero"));
            meta.setEquippable(eq);
        }
    }

    /**
     * Actualiza ítems de TrajanoItems antiguos en el inventario de un jugador para que
     * reciban item_model y modelo de armadura custom sin perder encantamientos ni durabilidad.
     */
    public boolean upgradeItemAppearance(ItemStack stack) {
        CustomItemDef def = identify(stack);
        if (def == null) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;

        NamespacedKey expectedModel = new NamespacedKey(NAMESPACE, def.getId());
        boolean needsModel = !expectedModel.equals(meta.getItemModel());
        boolean needsEquip = (def == CustomItemDef.BOTAS_VIENTO || def == CustomItemDef.CASCO_MINERO)
            && (!meta.hasEquippable() || meta.getEquippable().getModel() == null);

        if (!needsModel && !needsEquip) return false;
        applyVisualComponents(meta, def);
        stack.setItemMeta(meta);
        return true;
    }

    public CustomItemDef identify(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) return null;
        String id = stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return CustomItemDef.fromId(id);
    }

    public void registerRecipes() {
        unregisterRecipes();

        // Espada Infernal: Blaze Rod + Diamond Sword + Magma Cream
        addRecipe("espada_infernal", CustomItemDef.ESPADA_INFERNAL,
            new String[]{" B ", "BSB", " M "},
            'B', Material.BLAZE_ROD, 'S', Material.DIAMOND_SWORD, 'M', Material.MAGMA_CREAM);

        // Martillo de Thor: Bloques de Hierro + Lightning Rod + Diamond Axe
        addRecipe("martillo_thor", CustomItemDef.MARTILLO_THOR,
            new String[]{"ILI", "IAI", " R "},
            'I', Material.IRON_BLOCK, 'L', Material.LIGHTNING_ROD, 'A', Material.DIAMOND_AXE, 'R', Material.BLAZE_ROD);

        // Bastón del End: Ender Eye + Blaze Rod + Ender Pearls
        addRecipe("baston_ender", CustomItemDef.BASTON_ENDER,
            new String[]{" P ", "PEP", " R "},
            'P', Material.ENDER_PEARL, 'E', Material.ENDER_EYE, 'R', Material.BLAZE_ROD);

        // Botas del Viento: Plumas + Diamond Boots + Sugar
        addRecipe("botas_viento", CustomItemDef.BOTAS_VIENTO,
            new String[]{"F F", "SBS", "F F"},
            'F', Material.FEATHER, 'S', Material.SUGAR, 'B', Material.DIAMOND_BOOTS);

        // Casco del Minero: Lantern + Golden Helmet + Diamond
        addRecipe("casco_minero", CustomItemDef.CASCO_MINERO,
            new String[]{" L ", "DHD", "   "},
            'L', Material.LANTERN, 'D', Material.DIAMOND, 'H', Material.GOLDEN_HELMET);

        // Muebles 3D
        addRecipe("sillon_real", CustomItemDef.SILLON_REAL,
            new String[]{"W W", "WWW", "P P"},
            'W', Material.RED_WOOL, 'P', Material.DARK_OAK_PLANKS);

        addRecipe("mesa_roble", CustomItemDef.MESA_ROBLE,
            new String[]{"PPP", " S ", " S "},
            'P', Material.DARK_OAK_SLAB, 'S', Material.DARK_OAK_FENCE);

        addRecipe("lampara_magica", CustomItemDef.LAMPARA_MAGICA,
            new String[]{" A ", "ALA", " I "},
            'A', Material.AMETHYST_SHARD, 'L', Material.SOUL_LANTERN, 'I', Material.IRON_INGOT);

        addRecipe("cofre_tesoro", CustomItemDef.COFRE_TESORO,
            new String[]{"GGG", "GEG", "GGG"},
            'G', Material.GOLD_INGOT, 'E', Material.ENDER_CHEST);
    }

    private void addRecipe(String keyName, CustomItemDef def, String[] shape, Object... ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, "recipe_" + keyName);
        ShapedRecipe recipe = new ShapedRecipe(key, createItem(def));
        recipe.shape(shape);
        for (int i = 0; i < ingredients.length; i += 2) {
            recipe.setIngredient((Character) ingredients[i], (Material) ingredients[i + 1]);
        }
        Bukkit.addRecipe(recipe);
        registeredRecipes.add(key);
    }

    public void unregisterRecipes() {
        for (NamespacedKey key : registeredRecipes) {
            Bukkit.removeRecipe(key);
        }
        registeredRecipes.clear();
    }
}
