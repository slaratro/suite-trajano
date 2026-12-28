package com.slaratro.trajano.mobs.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.mobs.TrajanoMobsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Escala mobs hostiles por distancia al spawn, gestiona Mini-Jefes con botín épico
 * y muestra barras de vida limpias en el nombre al recibir daño.
 */
public final class MobLevelListener implements Listener {

    private static final List<String> ENCHANT_POOL = List.of(
        "deshojador", "talador", "fundicion", "iman", "cosechador", "veta"
    );

    private final TrajanoMobsPlugin plugin;
    private final NamespacedKey levelKey;
    private final NamespacedKey bossKey;

    public MobLevelListener(TrajanoMobsPlugin plugin) {
        this.plugin = plugin;
        this.levelKey = new NamespacedKey(plugin, "mob_level");
        this.bossKey = new NamespacedKey(plugin, "mob_boss");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Enemy) || entity instanceof Boss) return;

        World world = entity.getWorld();
        if (plugin.getConfig().getStringList("disabled-worlds").contains(world.getName())) {
            return;
        }

        // Evitar multiplicar mobs de spawners artificiales como Mini-Jefes
        boolean fromSpawner = event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER;
        int level = computeLevel(entity);
        boolean isMiniBoss = !fromSpawner
            && plugin.getConfig().getBoolean("mini-boss.enabled", true)
            && ThreadLocalRandom.current().nextDouble() < plugin.getConfig().getDouble("mini-boss.spawn-chance", 0.03);

        applyLevel(entity, level, isMiniBoss);
    }

    public void applyLevel(LivingEntity entity, int level, boolean miniBoss) {
        int maxLvl = plugin.getConfig().getInt("scaling.max-level", 50);
        int clamped = Math.max(1, Math.min(level, maxLvl));

        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(levelKey, PersistentDataType.INTEGER, clamped);
        pdc.set(bossKey, PersistentDataType.BYTE, (byte) (miniBoss ? 1 : 0));

        double hpBonus = plugin.getConfig().getDouble("scaling.health-bonus-per-level", 0.04);
        double dmgBonus = plugin.getConfig().getDouble("scaling.damage-bonus-per-level", 0.025);
        double bossHpMult = miniBoss ? plugin.getConfig().getDouble("mini-boss.health-multiplier", 2.6) : 1.0;
        double bossDmgMult = miniBoss ? plugin.getConfig().getDouble("mini-boss.damage-multiplier", 1.45) : 1.0;

        AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr != null) {
            double newHp = Math.min(500.0, maxHealthAttr.getBaseValue() * (1.0 + (clamped - 1) * hpBonus) * bossHpMult);
            maxHealthAttr.setBaseValue(newHp);
            entity.setHealth(newHp);
        }

        AttributeInstance dmgAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            double newDmg = dmgAttr.getBaseValue() * (1.0 + (clamped - 1) * dmgBonus) * bossDmgMult;
            dmgAttr.setBaseValue(newDmg);
        }

        if (miniBoss) {
            entity.setGlowing(true);
            entity.getWorld().spawnParticle(Particle.FLAME, entity.getLocation().add(0, 1, 0), 18, 0.4, 0.6, 0.4, 0.03);
        }

        updateNameplate(entity, clamped, miniBoss, entity.getHealth());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        Integer lvl = pdc.get(levelKey, PersistentDataType.INTEGER);
        if (lvl == null) return;
        boolean boss = pdc.getOrDefault(bossKey, PersistentDataType.BYTE, (byte) 0) == 1;
        double afterHp = Math.max(0.0, entity.getHealth() - event.getFinalDamage());
        updateNameplate(entity, lvl, boss, afterHp);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        Integer lvl = pdc.get(levelKey, PersistentDataType.INTEGER);
        if (lvl == null) return;

        boolean boss = pdc.getOrDefault(bossKey, PersistentDataType.BYTE, (byte) 0) == 1;
        double xpPerLvl = plugin.getConfig().getDouble("scaling.xp-bonus-per-level", 0.05);
        int baseXp = event.getDroppedExp();
        if (baseXp > 0) {
            event.setDroppedExp((int) Math.round(baseXp * (1.0 + (lvl - 1) * xpPerLvl) * (boss ? 3.0 : 1.0)));
        }

        Player killer = entity.getKiller();
        if (killer == null) return;

        double moneyPerLvl = plugin.getConfig().getDouble("scaling.money-per-level", 1.2);
        double money = Math.round(lvl * moneyPerLvl * 100.0) / 100.0;
        if (boss) {
            money += plugin.getConfig().getDouble("mini-boss.money-reward", 350.0);
            event.getDrops().add(new ItemStack(Material.DIAMOND, ThreadLocalRandom.current().nextInt(1, 3)));
            event.getDrops().add(new ItemStack(Material.GOLDEN_APPLE, 1));

            double bookChance = plugin.getConfig().getDouble("mini-boss.enchant-book-chance", 0.25);
            String bookNote = "";
            if (ThreadLocalRandom.current().nextDouble() < bookChance && Bukkit.getPluginManager().getPlugin("TrajanoEnchants") != null) {
                String ench = ENCHANT_POOL.get(ThreadLocalRandom.current().nextInt(ENCHANT_POOL.size()));
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "tenchant dar " + killer.getName() + " " + ench + " 1");
                bookNote = " <light_purple>+ Libro Encantado Custom</light_purple>";
            }

            killer.playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
            entity.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, entity.getLocation().add(0, 1, 0), 28, 0.5, 0.5, 0.5, 0.1);
            TextUtil.send(killer, "<gradient:#ef4444:#f59e0b><bold>☠ ¡MINI-JEFE DERROTADO (Nv." + lvl + ")!</bold></gradient> <green>+$" + TextUtil.formatMoney(money) + "</green>" + bookNote);
        }

        if (plugin.getEconomy() != null && money > 0) {
            plugin.getEconomy().depositPlayer(killer, money);
        }
    }

    private int computeLevel(LivingEntity entity) {
        World w = entity.getWorld();
        double dist = entity.getLocation().distance(w.getSpawnLocation());
        int blocksPerLvl = Math.max(20, plugin.getConfig().getInt("scaling.blocks-per-level", 120));
        int base = 1 + (int) (dist / blocksPerLvl);
        if (w.getEnvironment() == World.Environment.NETHER) base += 8;
        if (w.getEnvironment() == World.Environment.THE_END) base += 15;
        int variance = ThreadLocalRandom.current().nextInt(-1, 3);
        int maxLvl = plugin.getConfig().getInt("scaling.max-level", 50);
        return Math.max(1, Math.min(maxLvl, base + variance));
    }

    private void updateNameplate(LivingEntity entity, int level, boolean miniBoss, double currentHp) {
        AttributeInstance maxAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
        String tierColor = level >= 35 ? "<dark_red>" : (level >= 20 ? "<red>" : (level >= 10 ? "<yellow>" : "<green>"));
        String mobName = readableMobName(entity);
        String prefix = miniBoss
            ? "<gradient:#ef4444:#f59e0b><bold>☠ JEFE</bold></gradient> " + tierColor + "[Nv." + level + "] "
            : tierColor + "[Nv." + level + "] <white>";

        entity.customName(TextUtil.parse(prefix + mobName + " <red>♥ " + (int) Math.ceil(currentHp) + "/" + (int) Math.ceil(maxHp)));
        entity.setCustomNameVisible(miniBoss);
    }

    private String readableMobName(LivingEntity entity) {
        String raw = entity.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }
}
