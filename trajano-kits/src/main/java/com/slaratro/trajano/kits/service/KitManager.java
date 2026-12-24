package com.slaratro.trajano.kits.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.kits.TrajanoKitsPlugin;
import com.slaratro.trajano.kits.model.KitDefinition;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class KitManager {

    private final TrajanoKitsPlugin plugin;
    private final File kitsFile;
    private final Map<String, KitDefinition> kits = new LinkedHashMap<>();

    public KitManager(TrajanoKitsPlugin plugin) {
        this.plugin = plugin;
        this.kitsFile = new File(plugin.getDataFolder(), "kits.yml");
    }

    public void load() {
        if (!kitsFile.exists()) {
            plugin.saveResource("kits.yml", false);
        }
        kits.clear();
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(kitsFile);
        ConfigurationSection section = cfg.getConfigurationSection("kits");
        if (section == null) return;

        Registry<Enchantment> enchantRegistry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);

        for (String id : section.getKeys(false)) {
            ConfigurationSection ks = section.getConfigurationSection(id);
            if (ks == null) continue;

            String displayName = ks.getString("display-name", "<yellow>" + id + "</yellow>");
            String description = ks.getString("description", "Kit personalizado de Trajano");
            Material icon = Material.matchMaterial(ks.getString("icon", "CHEST"));
            if (icon == null) icon = Material.CHEST;
            long cooldown = ks.getLong("cooldown-seconds", 3600L);
            boolean requirePerm = ks.getBoolean("require-permission", false);

            List<ItemStack> items = new ArrayList<>();
            // Soporte para items serializados nativos (creados con /kit crear)
            List<?> rawList = ks.getList("serialized-items");
            if (rawList != null && !rawList.isEmpty()) {
                for (Object obj : rawList) {
                    if (obj instanceof ItemStack stack && stack.getType() != Material.AIR) {
                        items.add(stack.clone());
                    }
                }
            } else {
                // Soporte para items declarativos en YAML
                List<Map<?, ?>> itemMaps = ks.getMapList("items");
                for (Map<?, ?> map : itemMaps) {
                    ItemStack parsed = parseItemMap(map, enchantRegistry);
                    if (parsed != null) items.add(parsed);
                }
            }

            String cleanId = id.toLowerCase(Locale.ROOT);
            kits.put(cleanId, new KitDefinition(cleanId, displayName, description, icon, cooldown, requirePerm, items));
        }
        plugin.getLogger().info("Cargados " + kits.size() + " kits desde kits.yml.");
    }

    private ItemStack parseItemMap(Map<?, ?> map, Registry<Enchantment> enchantRegistry) {
        Object matObj = map.get("material");
        if (matObj == null) return null;
        Material mat = Material.matchMaterial(matObj.toString());
        if (mat == null) return null;

        int amount = map.get("amount") instanceof Number n ? n.intValue() : 1;
        ItemStack stack = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        if (map.get("potion-type") != null && meta instanceof PotionMeta pm) {
            try {
                pm.setBasePotionType(PotionType.valueOf(map.get("potion-type").toString().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {}
        }

        if (map.get("enchants") instanceof Map<?, ?> enchMap) {
            for (Map.Entry<?, ?> e : enchMap.entrySet()) {
                String keyName = e.getKey().toString().toLowerCase(Locale.ROOT);
                int lvl = e.getValue() instanceof Number n ? n.intValue() : 1;
                Enchantment ench = enchantRegistry.get(NamespacedKey.minecraft(keyName));
                if (ench != null) {
                    meta.addEnchant(ench, lvl, true);
                }
            }
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public Collection<KitDefinition> getAllKits() {
        return kits.values();
    }

    public KitDefinition getKit(String id) {
        return kits.get(id.toLowerCase(Locale.ROOT));
    }

    public long getRemainingCooldownSeconds(Player player, KitDefinition kit) {
        if (player.hasPermission("trajano.kit.bypass") || kit.cooldownSeconds() <= 0) {
            return 0L;
        }
        long last = plugin.getCooldownDatabase().getLastClaim(player.getUniqueId(), kit.id());
        if (last == 0L) return 0L;
        long elapsedSec = (System.currentTimeMillis() - last) / 1000L;
        return Math.max(0L, kit.cooldownSeconds() - elapsedSec);
    }

    public boolean claimKit(Player player, KitDefinition kit) {
        if (kit.requirePermission() && !player.hasPermission(kit.permissionNode())) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No tienes permiso para reclamar este kit.</red>");
            return false;
        }

        long remaining = getRemainingCooldownSeconds(player, kit);
        if (remaining > 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Debes esperar</red> <yellow>" + formatDuration(remaining) + "</yellow> <red>para reclamar este kit de nuevo.</red>");
            return false;
        }

        // Entrega segura: nunca sobrescribe armadura equipada; dropea excedente si el inventario está lleno
        PlayerInventory inv = player.getInventory();
        for (ItemStack template : kit.items()) {
            ItemStack item = template.clone();
            if (tryEquipIfEmpty(inv, item)) continue;
            Map<Integer, ItemStack> overflow = inv.addItem(item);
            for (ItemStack rem : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }

        plugin.getCooldownDatabase().recordClaimAsync(player.getUniqueId(), kit.id(), System.currentTimeMillis());
        TextUtil.playLevelUp(player);
        TextUtil.send(player, "<green>¡Has reclamado el</green> " + kit.displayName() + "<green>!</green>");
        return true;
    }

    private boolean tryEquipIfEmpty(PlayerInventory inv, ItemStack item) {
        String name = item.getType().name();
        if (name.endsWith("_HELMET") && inv.getHelmet() == null) { inv.setHelmet(item); return true; }
        if (name.endsWith("_CHESTPLATE") && inv.getChestplate() == null) { inv.setChestplate(item); return true; }
        if (name.endsWith("_LEGGINGS") && inv.getLeggings() == null) { inv.setLeggings(item); return true; }
        if (name.endsWith("_BOOTS") && inv.getBoots() == null) { inv.setBoots(item); return true; }
        return false;
    }

    public boolean createFromInventory(Player player, String rawId, long cooldownSeconds) {
        String id = rawId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (id.isEmpty()) return false;

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor != null && armor.getType() != Material.AIR) items.add(armor.clone());
        }
        for (ItemStack content : player.getInventory().getStorageContents()) {
            if (content != null && content.getType() != Material.AIR) items.add(content.clone());
        }
        if (items.isEmpty()) return false;

        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(kitsFile);
        String base = "kits." + id;
        cfg.set(base + ".display-name", "<gold><bold>Kit " + id + "</bold></gold>");
        cfg.set(base + ".description", "Kit creado por " + player.getName());
        cfg.set(base + ".icon", items.get(0).getType().name());
        cfg.set(base + ".cooldown-seconds", Math.max(0, cooldownSeconds));
        cfg.set(base + ".require-permission", false);
        cfg.set(base + ".serialized-items", items);

        try {
            cfg.save(kitsFile);
            load();
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar kits.yml: " + e.getMessage());
            return false;
        }
    }

    public boolean deleteKit(String rawId) {
        String id = rawId.toLowerCase(Locale.ROOT);
        if (!kits.containsKey(id)) return false;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(kitsFile);
        cfg.set("kits." + id, null);
        try {
            cfg.save(kitsFile);
            load();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static String formatDuration(long seconds) {
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long mins = (seconds % 3600) / 60;
        long secs = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (mins > 0) sb.append(mins).append("m ");
        if (secs > 0 || sb.isEmpty()) sb.append(secs).append("s");
        return sb.toString().trim();
    }
}
