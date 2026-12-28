package com.slaratro.trajano.eventos.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import com.slaratro.trajano.eventos.storage.StreakDatabase.StreakRecord;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gestiona la racha de conexión diaria (Día 1 al Día 7) con premios crecientes
 * y Libro Encantado Custom al completar los 7 días.
 */
public final class DailyStreakService {

    private static final List<String> CUSTOM_ENCHANTS = List.of(
        "deshojador", "talador", "fundicion", "iman", "cosechador", "veta"
    );

    private final TrajanoEventosPlugin plugin;
    private final Map<UUID, StreakRecord> cache = new ConcurrentHashMap<>();

    public DailyStreakService(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
    }

    public StreakRecord getRecord(UUID uuid) {
        return cache.computeIfAbsent(uuid, k -> plugin.getDatabase().load(k));
    }

    public void unload(UUID uuid) {
        cache.remove(uuid);
    }

    public boolean canClaimToday(UUID uuid) {
        StreakRecord rec = getRecord(uuid);
        return rec.lastClaimDate() == null || !rec.lastClaimDate().equals(LocalDate.now());
    }

    /**
     * Devuelve el día (1..7) que corresponde reclamar hoy (o el último reclamado si ya reclamó hoy).
     */
    public int getNextClaimableDay(UUID uuid) {
        StreakRecord rec = getRecord(uuid);
        LocalDate today = LocalDate.now();
        if (rec.lastClaimDate() == null) return 1;
        if (rec.lastClaimDate().equals(today)) return Math.max(1, rec.currentDay());

        long daysBetween = ChronoUnit.DAYS.between(rec.lastClaimDate(), today);
        if (daysBetween == 1) {
            return (rec.currentDay() % 7) + 1;
        }
        return 1; // Se cortó la racha, reinicia al Día 1
    }

    public int getDisplayedStreakDay(UUID uuid) {
        StreakRecord rec = getRecord(uuid);
        if (rec.lastClaimDate() == null) return 0;
        long daysBetween = ChronoUnit.DAYS.between(rec.lastClaimDate(), LocalDate.now());
        return daysBetween <= 1 ? rec.currentDay() : 0;
    }

    public boolean claim(Player player) {
        UUID uuid = player.getUniqueId();
        if (!canClaimToday(uuid)) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Ya reclamaste tu recompensa diaria de hoy. ¡Vuelve mañana!</red>");
            return false;
        }

        int day = getNextClaimableDay(uuid);
        StreakRecord old = getRecord(uuid);
        StreakRecord updated = new StreakRecord(day, LocalDate.now(), old.totalClaims() + 1);
        cache.put(uuid, updated);
        plugin.getDatabase().saveAsync(uuid, updated);

        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("daily-streak.days." + day);
        double money = sec != null ? sec.getDouble("money", 150.0 * day) : 150.0 * day;
        int xpLevels = sec != null ? sec.getInt("xp-levels", day + 1) : day + 1;
        String itemName = sec != null ? sec.getString("item", "GOLDEN_APPLE") : "GOLDEN_APPLE";
        int amount = sec != null ? sec.getInt("amount", 1) : 1;
        boolean giveEnchantBook = sec != null && sec.getBoolean("enchant-book", day == 7);

        if (plugin.getEconomy() != null && money > 0) {
            plugin.getEconomy().depositPlayer(player, money);
        }
        if (xpLevels > 0) {
            player.giveExpLevels(xpLevels);
        }
        Material mat = Material.matchMaterial(itemName);
        if (mat != null && amount > 0) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(mat, amount));
            for (ItemStack rem : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }

        String extraBookText = "";
        if (giveEnchantBook && Bukkit.getPluginManager().getPlugin("TrajanoEnchants") != null) {
            String ench = CUSTOM_ENCHANTS.get(ThreadLocalRandom.current().nextInt(CUSTOM_ENCHANTS.size()));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "tenchant dar " + player.getName() + " " + ench + " 1");
            extraBookText = " <light_purple>+ Libro Encantado Custom</light_purple>";
        }

        TextUtil.playLevelUp(player);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 25, 0.5, 0.5, 0.5, 0.1);
        TextUtil.sendTitle(
            player,
            "<gradient:#fbbf24:#f97316><bold>¡DÍA " + day + " RECLAMADO!</bold></gradient>",
            "<green>+$" + TextUtil.formatMoney(money) + "</green> <aqua>+" + xpLevels + " Nv.XP</aqua>" + extraBookText
        );
        TextUtil.send(player, "<green>Reclamaste tu recompensa del <yellow><bold>Día " + day + "</bold></yellow>!</green>");

        if (day == 7) {
            Bukkit.broadcast(TextUtil.prefixed("<yellow>" + player.getName() + "</yellow> <gray>completó su</gray> <gold><bold>Racha de 7 Días</bold></gold> <gray>y recibió el gran premio!</gray>"));
        }
        return true;
    }
}
