package com.slaratro.trajano.items.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ejecuta las habilidades activas de armas custom y los efectos pasivos de armaduras custom.
 */
public final class AbilityAndArmorListener implements Listener {

    private final TrajanoItemsPlugin plugin;
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();
    private BukkitTask armorTask;

    public AbilityAndArmorListener(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
    }

    public void startArmorTask() {
        armorTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                ItemStack boots = p.getInventory().getBoots();
                if (plugin.getRegistry().identify(boots) == CustomItemDef.BOTAS_VIENTO) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1, true, false, false));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 0, true, false, false));
                    if (p.isSprinting()) {
                        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.1, 0), 2, 0.15, 0.05, 0.15, 0.01);
                    }
                }

                ItemStack helmet = p.getInventory().getHelmet();
                if (plugin.getRegistry().identify(helmet) == CustomItemDef.CASCO_MINERO) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 260, 0, true, false, false));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, 0, true, false, false));
                }
            }
        }, 20L, 20L);
    }

    public void shutdown() {
        if (armorTask != null) {
            armorTask.cancel();
            armorTask = null;
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        CustomItemDef def = plugin.getRegistry().identify(player.getInventory().getItemInMainHand());
        if (def == null || def.getCategory() != CustomItemDef.Category.WEAPON) return;

        switch (def) {
            case ESPADA_INFERNAL -> {
                if (!checkCooldown(player, "infernal", 4000L)) return;
                castFireWave(player);
            }
            case MARTILLO_THOR -> {
                if (!checkCooldown(player, "thor", 6000L)) return;
                castLightningStrike(player);
            }
            case BASTON_ENDER -> {
                if (!checkCooldown(player, "ender", 3000L)) return;
                castEnderBlink(player);
            }
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeleeHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        CustomItemDef def = plugin.getRegistry().identify(player.getInventory().getItemInMainHand());
        if (def == CustomItemDef.ESPADA_INFERNAL) {
            target.setFireTicks(120);
            target.getWorld().spawnParticle(Particle.FLAME, target.getLocation().add(0, 1, 0), 14, 0.4, 0.5, 0.4, 0.04);
        } else if (def == CustomItemDef.MARTILLO_THOR && checkCooldown(player, "thor_hit", 5000L)) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            target.damage(4.0, player);
        }
    }

    private void castFireWave(Player player) {
        Location center = player.getLocation();
        Vector dir = center.getDirection().normalize();

        player.getWorld().playSound(center, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 0.9f);
        for (int dist = 2; dist <= 5; dist++) {
            Location point = center.clone().add(dir.clone().multiply(dist));
            player.getWorld().spawnParticle(Particle.FLAME, point.clone().add(0, 1, 0), 12, 0.6, 0.3, 0.6, 0.04);

            // Enciende el suelo frente al jugador (como en el video de ItemsAdder)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block b = point.clone().add(dx, 0, dz).getBlock();
                    Block below = b.getRelative(BlockFace.DOWN);
                    if (b.getType() == Material.AIR && below.getType().isSolid()) {
                        b.setType(Material.FIRE);
                    }
                }
            }
        }

        for (Entity e : player.getNearbyEntities(5.0, 3.0, 5.0)) {
            if (e instanceof LivingEntity le && !e.getUniqueId().equals(player.getUniqueId())) {
                le.setFireTicks(140);
                le.damage(5.0, player);
            }
        }
        TextUtil.sendActionBar(player, "<#fb923c><bold>🔥 ¡Ola Infernal activada!</bold></#fb923c>");
    }

    private void castLightningStrike(Player player) {
        RayTraceResult trace = player.rayTraceBlocks(24.0, FluidCollisionMode.NEVER);
        Location targetLoc = trace != null && trace.getHitBlock() != null
            ? trace.getHitBlock().getLocation().add(0.5, 1.0, 0.5)
            : player.getLocation().add(player.getLocation().getDirection().multiply(12));

        targetLoc.getWorld().strikeLightningEffect(targetLoc);
        targetLoc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, targetLoc, 25, 0.8, 0.8, 0.8, 0.1);
        for (Entity e : targetLoc.getWorld().getNearbyEntities(targetLoc, 3.5, 3.5, 3.5)) {
            if (e instanceof LivingEntity le && !e.getUniqueId().equals(player.getUniqueId())) {
                le.damage(8.0, player);
            }
        }
        TextUtil.sendActionBar(player, "<aqua><bold>⚡ ¡Rayo de Thor invocado!</bold></aqua>");
    }

    private void castEnderBlink(Player player) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location safe = player.getLocation();

        for (int i = 1; i <= 10; i++) {
            Location step = eye.clone().add(dir.clone().multiply(i));
            Block feet = step.getBlock();
            Block head = feet.getRelative(BlockFace.UP);
            if (!feet.isPassable() || !head.isPassable()) break;
            safe = feet.getLocation().add(0.5, 0.0, 0.5);
            safe.setYaw(player.getLocation().getYaw());
            safe.setPitch(player.getLocation().getPitch());
        }

        player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.1);
        player.teleport(safe);
        player.getWorld().playSound(safe, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
        player.getWorld().spawnParticle(Particle.PORTAL, safe.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.1);
        player.setFallDistance(0f);
    }

    private boolean checkCooldown(Player player, String ability, long durationMs) {
        String key = player.getUniqueId() + ":" + ability;
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(key, 0L);
        if (now < until) {
            double left = (until - now) / 1000.0;
            TextUtil.sendActionBar(player, "<red>⏳ Espera <yellow>" + String.format("%.1fs", left) + "</yellow> para volver a usar esta habilidad.</red>");
            return false;
        }
        cooldowns.put(key, now + durationMs);
        return true;
    }
}
