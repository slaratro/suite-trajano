package com.slaratro.trajano.tienda.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.tienda.TrajanoTiendaPlugin;
import com.slaratro.trajano.tienda.model.ShopModels.ShopCategory;
import com.slaratro.trajano.tienda.model.ShopModels.ShopItem;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ShopManager {

    private final TrajanoTiendaPlugin plugin;
    private final File shopFile;
    private YamlConfiguration cfg;
    private final Map<String, ShopCategory> categories = new LinkedHashMap<>();
    private final Map<Material, ShopItem> byMaterial = new EnumMap<>(Material.class);
    private final Map<Material, Double> dynamicMultipliers = new EnumMap<>(Material.class);

    public ShopManager(TrajanoTiendaPlugin plugin) {
        this.plugin = plugin;
        this.shopFile = new File(plugin.getDataFolder(), "shop.yml");
    }

    public void load() {
        if (!shopFile.exists()) {
            plugin.saveResource("shop.yml", false);
        }
        cfg = YamlConfiguration.loadConfiguration(shopFile);
        categories.clear();
        byMaterial.clear();

        ConfigurationSection cats = cfg.getConfigurationSection("categories");
        if (cats == null) return;

        for (String id : cats.getKeys(false)) {
            ConfigurationSection cs = cats.getConfigurationSection(id);
            if (cs == null) continue;

            String name = cs.getString("name", "<yellow>" + id + "</yellow>");
            Material icon = Material.matchMaterial(cs.getString("icon", "CHEST"));
            if (icon == null || !icon.isItem() || icon.isAir()) icon = Material.CHEST;
            String desc = cs.getString("description", "");

            List<ShopItem> items = new ArrayList<>();
            for (Map<?, ?> map : cs.getMapList("items")) {
                Object mObj = map.get("material");
                if (mObj == null) continue;
                Material mat = Material.matchMaterial(mObj.toString());
                if (mat == null || !mat.isItem() || mat.isAir()) continue;
                double buy = map.get("buy") instanceof Number n ? n.doubleValue() : -1.0;
                double sell = map.get("sell") instanceof Number n ? n.doubleValue() : -1.0;
                ShopItem si = new ShopItem(mat, buy, sell);
                items.add(si);
                byMaterial.putIfAbsent(mat, si);
            }

            if (!items.isEmpty()) {
                categories.put(id.toLowerCase(Locale.ROOT), new ShopCategory(id.toLowerCase(Locale.ROOT), name, icon, desc, items));
            }
        }
        plugin.getLogger().info("Cargadas " + categories.size() + " categorías y " + byMaterial.size() + " productos en TrajanoTienda.");
    }

    public Collection<ShopCategory> getCategories() { return categories.values(); }
    public ShopCategory getCategory(String id) { return categories.get(id.toLowerCase(Locale.ROOT)); }
    public ShopItem getItem(Material mat) { return byMaterial.get(mat); }
    public int getTotalProducts() { return byMaterial.size(); }

    public List<ShopItem> searchItems(String query) {
        if (query == null || query.isBlank()) return new ArrayList<>(byMaterial.values());
        String[] tokens = query.trim().toLowerCase(Locale.ROOT).replace("_", " ").split("\\s+");
        List<ShopItem> matches = new ArrayList<>();
        for (ShopItem item : byMaterial.values()) {
            String hay = item.material().name().toLowerCase(Locale.ROOT).replace("_", " ");
            boolean ok = true;
            for (String token : tokens) {
                if (!hay.contains(token)) {
                    ok = false;
                    break;
                }
            }
            if (ok) matches.add(item);
        }
        return matches;
    }

    public double getMultiplier(Material mat) {
        if (cfg == null || !cfg.getBoolean("dynamic-pricing.enabled", true)) return 1.0;
        return dynamicMultipliers.getOrDefault(mat, 1.0);
    }

    public double getBuyPrice(ShopItem item) {
        if (item.baseBuy() <= 0) return -1.0;
        return Math.round(item.baseBuy() * getMultiplier(item.material()) * 100.0) / 100.0;
    }

    public double getSellPrice(ShopItem item) {
        if (item.baseSell() <= 0) return -1.0;
        return Math.round(item.baseSell() * getMultiplier(item.material()) * 100.0) / 100.0;
    }

    private void adjustDemand(Material mat, int deltaUnits) {
        if (cfg == null || !cfg.getBoolean("dynamic-pricing.enabled", true)) return;
        double min = cfg.getDouble("dynamic-pricing.min-multiplier", 0.75);
        double max = cfg.getDouble("dynamic-pricing.max-multiplier", 1.35);
        double step = cfg.getDouble("dynamic-pricing.step-per-unit", 0.0005);
        double current = dynamicMultipliers.getOrDefault(mat, 1.0);
        double next = Math.max(min, Math.min(max, current + (deltaUnits * step)));
        dynamicMultipliers.put(mat, next);
    }

    public boolean buy(Player player, ShopItem item, int requestedAmount) {
        int amount = Math.max(1, Math.min(requestedAmount, item.material().getMaxStackSize()));
        double unit = getBuyPrice(item);
        if (unit <= 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Este objeto no está disponible para compra.</red>");
            return false;
        }
        double total = Math.round(unit * amount * 100.0) / 100.0;
        if (!plugin.getEconomy().has(player, total)) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Te falta dinero (<green>$" + TextUtil.formatMoney(total) + "</green>).</red>");
            return false;
        }

        plugin.getEconomy().withdrawPlayer(player, total);
        adjustDemand(item.material(), amount);

        Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(item.material(), amount));
        for (ItemStack rem : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rem);
        }

        TextUtil.playOk(player);
        TextUtil.sendActionBar(player, "<green>Compraste " + amount + "x " + formatMat(item.material()) + "</green> <gray>por</gray> <yellow>$" + TextUtil.formatMoney(total) + "</yellow>");
        return true;
    }

    public boolean sell(Player player, ShopItem item, int requestedAmount) {
        double unit = getSellPrice(item);
        if (unit <= 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Este objeto no se puede vender.</red>");
            return false;
        }

        int owned = countSellable(player, item.material());
        if (owned <= 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No tienes <white>" + formatMat(item.material()) + "</white> para vender.</red>");
            return false;
        }

        int qty = Math.min(owned, requestedAmount);
        removeSellable(player, item.material(), qty);
        double total = Math.round(unit * qty * 100.0) / 100.0;
        plugin.getEconomy().depositPlayer(player, total);
        adjustDemand(item.material(), -qty);

        TextUtil.playOk(player);
        TextUtil.sendActionBar(player, "<green>+$" + TextUtil.formatMoney(total) + "</green> <gray>(Vendiste " + qty + "x " + formatMat(item.material()) + ")</gray>");
        return true;
    }

    public void sellHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR || hand.getAmount() <= 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No tienes ningún objeto en la mano.</red>");
            return;
        }
        if (isProtectedCustomItem(hand)) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No puedes vender ítems renombrados o encantados con /vender por seguridad.</red>");
            return;
        }
        ShopItem item = byMaterial.get(hand.getType());
        if (item == null || getSellPrice(item) <= 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Este objeto no tiene precio de venta en la tienda.</red>");
            return;
        }

        int qty = hand.getAmount();
        double total = Math.round(getSellPrice(item) * qty * 100.0) / 100.0;
        player.getInventory().setItemInMainHand(null);
        plugin.getEconomy().depositPlayer(player, total);
        adjustDemand(item.material(), -qty);

        TextUtil.playLevelUp(player);
        TextUtil.send(player, "<green>Vendiste <white>" + qty + "x " + formatMat(item.material()) + "</white> por <yellow>$" + TextUtil.formatMoney(total) + "</yellow>!</green>");
    }

    public void sellAll(Player player) {
        int totalItems = 0;
        double totalEarned = 0.0;

        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() == Material.AIR || isProtectedCustomItem(stack)) continue;
            ShopItem item = byMaterial.get(stack.getType());
            if (item == null) continue;
            double unit = getSellPrice(item);
            if (unit <= 0) continue;

            int qty = stack.getAmount();
            totalItems += qty;
            totalEarned += unit * qty;
            adjustDemand(item.material(), -qty);
            contents[i] = null;
        }

        if (totalItems == 0) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No tienes objetos vendibles en tu inventario.</red>");
            return;
        }

        player.getInventory().setStorageContents(contents);
        totalEarned = Math.round(totalEarned * 100.0) / 100.0;
        plugin.getEconomy().depositPlayer(player, totalEarned);

        TextUtil.playLevelUp(player);
        TextUtil.send(player, "<green>¡Vendiste <white>" + totalItems + "</white> objetos del inventario por <yellow>$" + TextUtil.formatMoney(totalEarned) + "</yellow>!</green>");
    }

    public void recordSaleDemand(Material mat, int soldUnits) {
        adjustDemand(mat, -soldUnits);
    }

    public boolean isProtectedCustomItem(ItemStack stack) {
        if (!stack.hasItemMeta()) return false;
        var meta = stack.getItemMeta();
        return meta.hasDisplayName() || meta.hasEnchants() || !meta.getPersistentDataContainer().getKeys().isEmpty();
    }

    private int countSellable(Player player, Material mat) {
        int total = 0;
        for (ItemStack s : player.getInventory().getStorageContents()) {
            if (s != null && s.getType() == mat && !isProtectedCustomItem(s)) {
                total += s.getAmount();
            }
        }
        return total;
    }

    private void removeSellable(Player player, Material mat, int toRemove) {
        int left = toRemove;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack s = contents[i];
            if (s == null || s.getType() != mat || isProtectedCustomItem(s)) continue;
            if (s.getAmount() <= left) {
                left -= s.getAmount();
                contents[i] = null;
            } else {
                s.setAmount(s.getAmount() - left);
                left = 0;
            }
        }
        player.getInventory().setStorageContents(contents);
    }

    public static String formatMat(Material mat) {
        String[] parts = mat.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
