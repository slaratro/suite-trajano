package com.slaratro.trajano.enchants.listener;

import com.slaratro.trajano.core.PlacedBlockTracker;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.enchants.TrajanoEnchantsPlugin;
import com.slaratro.trajano.enchants.model.CustomEnchantType;
import com.slaratro.trajano.enchants.service.EnchantManager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ejecuta los efectos y bonus escalables por nivel de Deshojador, Talador, Fundición,
 * Imán, Cosechador y Veta. Mantener SHIFT pausa TODOS los encantamientos personalizados.
 */
public final class EnchantEffectsListener implements Listener {

    private final TrajanoEnchantsPlugin plugin;
    private final PlacedBlockTracker placedTracker;
    private final Set<UUID> activeChains = new HashSet<>();

    public EnchantEffectsListener(TrajanoEnchantsPlugin plugin) {
        this.plugin = plugin;
        this.placedTracker = new PlacedBlockTracker(plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            placedTracker.markPlaced(event.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;

        Block block = event.getBlock();
        boolean wasPlacedByPlayer = placedTracker.consumeIfPlaced(block);

        // Mantener SHIFT desactiva temporalmente todos los encantamientos personalizados
        if (player.isSneaking()) return;

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        EnchantManager em = plugin.getEnchantManager();

        // Bonus XP de Imán II al romper bloques con XP
        int imanLvl = em.getLevel(tool, CustomEnchantType.IMAN);
        if (imanLvl >= 2 && em.isEnabled(CustomEnchantType.IMAN) && event.getExpToDrop() > 0) {
            double bonus = plugin.getConfig().getDouble("enchants.iman.xp-bonus-lvl2", 0.25);
            int totalXp = (int) Math.max(1, Math.round(event.getExpToDrop() * (1.0 + bonus)));
            event.setExpToDrop(0);
            player.giveExp(totalXp);
        }

        // 1. DESHOJADOR (Azadas -> Hojas naturales + bonus escalable de Manzanas Doradas)
        int deshojadorLvl = em.getLevel(tool, CustomEnchantType.DESHOJADOR);
        if (deshojadorLvl > 0 && em.isEnabled(CustomEnchantType.DESHOJADOR)
            && !activeChains.contains(player.getUniqueId())
            && Tag.ITEMS_HOES.isTagged(tool.getType())
            && Tag.LEAVES.isTagged(block.getType())) {

            // Bonus en la propia hoja inicial si es natural
            if (!(block.getBlockData() instanceof Leaves ld && ld.isPersistent())) {
                rollLeafBonus(player, block.getLocation().add(0.5, 0.5, 0.5), deshojadorLvl, imanLvl > 0);
            }

            int limit = plugin.getConfig().getInt("enchants.deshojador.max-blocks." + deshojadorLvl, 24 * deshojadorLvl);
            List<Block> leaves = findConnected(block, limit, b ->
                Tag.LEAVES.isTagged(b.getType())
                    && !(b.getBlockData() instanceof Leaves leafData && leafData.isPersistent())
            );
            if (!leaves.isEmpty()) {
                runStaggeredBreak(player, leaves, tool, Sound.BLOCK_AZALEA_LEAVES_BREAK, false, CustomEnchantType.DESHOJADOR, deshojadorLvl, null);
            }
            return;
        }

        // 2. TALADOR (Hachas -> Troncos naturales + replantado en Lv.III + bonus carbón/pepitas oro)
        int taladorLvl = em.getLevel(tool, CustomEnchantType.TALADOR);
        if (taladorLvl > 0 && em.isEnabled(CustomEnchantType.TALADOR)
            && !wasPlacedByPlayer
            && !activeChains.contains(player.getUniqueId())
            && Tag.ITEMS_AXES.isTagged(tool.getType())
            && Tag.LOGS.isTagged(block.getType())) {

            rollWoodBonus(player, block.getLocation().add(0.5, 0.5, 0.5), taladorLvl, imanLvl > 0);

            Material logType = block.getType();
            int limit = plugin.getConfig().getInt("enchants.talador.max-blocks." + taladorLvl, 20 * taladorLvl);
            List<Block> logs = findConnected(block, limit, b ->
                b.getType() == logType && !placedTracker.isPlaced(b)
            );
            Material saplingToReplant = taladorLvl >= 3 ? saplingForLog(logType) : null;
            if (!logs.isEmpty()) {
                runStaggeredBreak(player, logs, tool, Sound.BLOCK_WOOD_BREAK, false, CustomEnchantType.TALADOR, taladorLvl, saplingToReplant != null ? () -> {
                    Block below = block.getRelative(BlockFace.DOWN);
                    if (block.getType() == Material.AIR && isSoilForSapling(below.getType())) {
                        block.setType(saplingToReplant);
                    }
                } : null);
            }
            return;
        }

        // 3. COSECHADOR (Azadas -> Cultivos maduros 3x3 / 5x5 + replantado + bonus Zanahoria Dorada)
        int cosechadorLvl = em.getLevel(tool, CustomEnchantType.COSECHADOR);
        if (cosechadorLvl > 0 && em.isEnabled(CustomEnchantType.COSECHADOR)
            && Tag.ITEMS_HOES.isTagged(tool.getType())
            && isMatureCrop(block)) {

            boolean hasMagnet = imanLvl > 0 && em.isEnabled(CustomEnchantType.IMAN);
            rollCropBonus(player, block.getLocation().add(0.5, 0.5, 0.5), cosechadorLvl, hasMagnet);

            int radius = cosechadorLvl >= 2 ? 2 : 1;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    Block target = block.getRelative(dx, 0, dz);
                    if (isMatureCrop(target) && consumeDurabilitySafely(tool)) {
                        harvestAndReplant(player, target, tool, hasMagnet, cosechadorLvl);
                    }
                }
            }
            Material centerCrop = block.getType();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (block.getType() == Material.AIR && block.getRelative(BlockFace.DOWN).getType() == Material.FARMLAND) {
                    block.setType(centerCrop);
                    if (block.getBlockData() instanceof Ageable ageable) {
                        ageable.setAge(0);
                        block.setBlockData(ageable);
                    }
                }
            }, 1L);
            return;
        }

        // 4. VETA (Picos -> VeinMiner + bonus mineral extra escalable)
        int vetaLvl = em.getLevel(tool, CustomEnchantType.VETA);
        if (vetaLvl > 0 && em.isEnabled(CustomEnchantType.VETA)
            && !wasPlacedByPlayer
            && !activeChains.contains(player.getUniqueId())
            && Tag.ITEMS_PICKAXES.isTagged(tool.getType())
            && isOre(block.getType())) {

            Material oreType = block.getType();
            int limit = plugin.getConfig().getInt("enchants.veta.max-blocks." + vetaLvl, 12 * vetaLvl);
            List<Block> ores = findConnected(block, limit, b ->
                b.getType() == oreType && !placedTracker.isPlaced(b)
            );
            if (!ores.isEmpty()) {
                boolean hasSmelt = em.getLevel(tool, CustomEnchantType.FUNDICION) > 0 && em.isEnabled(CustomEnchantType.FUNDICION);
                runStaggeredBreak(player, ores, tool, Sound.BLOCK_STONE_BREAK, hasSmelt, CustomEnchantType.VETA, vetaLvl, null);
            }
        }
    }

    /**
     * FUNDICIÓN (I-II) + IMÁN aplicados a los drops del bloque roto por el jugador.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDropItem(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE || player.isSneaking()) return;

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        EnchantManager em = plugin.getEnchantManager();
        int smeltLvl = em.isEnabled(CustomEnchantType.FUNDICION) ? em.getLevel(tool, CustomEnchantType.FUNDICION) : 0;
        boolean hasSmelt = smeltLvl > 0 && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) == 0;
        boolean hasMagnet = em.isEnabled(CustomEnchantType.IMAN) && em.getLevel(tool, CustomEnchantType.IMAN) > 0;

        if (!hasSmelt && !hasMagnet) return;

        Location loc = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
        Iterator<Item> it = event.getItems().iterator();
        boolean smeltedAny = false;
        double doubleChance = plugin.getConfig().getDouble("enchants.fundicion.double-ingot-chance-lvl2", 0.15);

        while (it.hasNext()) {
            Item droppedEntity = it.next();
            ItemStack stack = droppedEntity.getItemStack();

            if (hasSmelt) {
                Material smelted = smeltResult(stack.getType());
                if (smelted != null) {
                    int amount = stack.getAmount();
                    if (smeltLvl >= 2 && isIngot(smelted) && ThreadLocalRandom.current().nextDouble() < doubleChance) {
                        amount += 1;
                        TextUtil.sendActionBar(player, "<#fb923c>🔥 ¡Fundición II duplicó un lingote!</#fb923c>");
                    }
                    stack = new ItemStack(smelted, amount);
                    droppedEntity.setItemStack(stack);
                    smeltedAny = true;
                }
            }

            if (hasMagnet) {
                HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
                if (overflow.isEmpty()) {
                    it.remove();
                } else {
                    droppedEntity.setItemStack(overflow.values().iterator().next());
                }
            }
        }

        if (smeltedAny) {
            event.getBlock().getWorld().spawnParticle(Particle.FLAME, loc, 6, 0.2, 0.2, 0.2, 0.02);
        }
    }

    /**
     * IMÁN en armas: entrega drops y XP bonus (Nv.II) directo al asesino (pausable con Shift).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer.isSneaking()) return;

        ItemStack weapon = killer.getInventory().getItemInMainHand();
        int imanLvl = plugin.getEnchantManager().getLevel(weapon, CustomEnchantType.IMAN);
        if (imanLvl <= 0 || !plugin.getEnchantManager().isEnabled(CustomEnchantType.IMAN)) {
            return;
        }

        if (imanLvl >= 2 && event.getDroppedExp() > 0) {
            double bonus = plugin.getConfig().getDouble("enchants.iman.xp-bonus-lvl2", 0.25);
            int totalXp = (int) Math.max(1, Math.round(event.getDroppedExp() * (1.0 + bonus)));
            event.setDroppedExp(0);
            killer.giveExp(totalXp);
        }

        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack drop = it.next();
            HashMap<Integer, ItemStack> overflow = killer.getInventory().addItem(drop);
            if (overflow.isEmpty()) {
                it.remove();
            } else {
                drop.setAmount(overflow.values().iterator().next().getAmount());
            }
        }
    }

    private void runStaggeredBreak(
        Player player,
        List<Block> blocks,
        ItemStack initialTool,
        Sound sound,
        boolean smelt,
        CustomEnchantType sourceEnchant,
        int sourceLevel,
        Runnable onComplete
    ) {
        EnchantManager em = plugin.getEnchantManager();
        boolean hasMagnet = em.getLevel(initialTool, CustomEnchantType.IMAN) > 0 && em.isEnabled(CustomEnchantType.IMAN);
        int smeltLvl = smelt ? em.getLevel(initialTool, CustomEnchantType.FUNDICION) : 0;
        double doubleIngotChance = plugin.getConfig().getDouble("enchants.fundicion.double-ingot-chance-lvl2", 0.15);
        double bonusOreChance = plugin.getConfig().getDouble("enchants.veta.bonus-ore-chance." + sourceLevel, 0.08 * sourceLevel);
        int perTick = Math.max(4, plugin.getConfig().getInt("general.blocks-per-tick", 12));

        activeChains.add(player.getUniqueId());
        new BukkitRunnable() {
            private int idx = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isSneaking()) {
                    finish();
                    return;
                }
                ItemStack currentTool = player.getInventory().getItemInMainHand();
                if (currentTool.getType() != initialTool.getType()) {
                    finish();
                    return;
                }

                int count = 0;
                while (idx < blocks.size() && count < perTick) {
                    Block target = blocks.get(idx++);
                    if (target.getType() == Material.AIR) continue;
                    if (!consumeDurabilitySafely(currentTool)) {
                        finish();
                        return;
                    }

                    Location center = target.getLocation().add(0.5, 0.5, 0.5);
                    Collection<ItemStack> drops = target.getDrops(currentTool, player);
                    target.getWorld().spawnParticle(Particle.BLOCK, center, 4, 0.25, 0.25, 0.25, target.getBlockData());
                    target.setType(Material.AIR, true);

                    for (ItemStack drop : drops) {
                        ItemStack finalDrop = drop;
                        if (smelt && currentTool.getEnchantmentLevel(Enchantment.SILK_TOUCH) == 0) {
                            Material smelted = smeltResult(drop.getType());
                            if (smelted != null) {
                                int amt = drop.getAmount();
                                if (smeltLvl >= 2 && isIngot(smelted) && ThreadLocalRandom.current().nextDouble() < doubleIngotChance) {
                                    amt += 1;
                                }
                                finalDrop = new ItemStack(smelted, amt);
                            }
                        }
                        if (sourceEnchant == CustomEnchantType.VETA && ThreadLocalRandom.current().nextDouble() < bonusOreChance) {
                            finalDrop = new ItemStack(finalDrop.getType(), finalDrop.getAmount() + 1);
                            target.getWorld().spawnParticle(Particle.END_ROD, center, 3, 0.2, 0.2, 0.2, 0.02);
                        }
                        deliverItem(player, center, finalDrop, hasMagnet);
                    }

                    // Bonus específicos por nivel del encantamiento en cadena
                    if (sourceEnchant == CustomEnchantType.DESHOJADOR) {
                        rollLeafBonus(player, center, sourceLevel, hasMagnet);
                    } else if (sourceEnchant == CustomEnchantType.TALADOR) {
                        rollWoodBonus(player, center, sourceLevel, hasMagnet);
                    }

                    count++;
                }

                if (count > 0) {
                    player.playSound(player.getLocation(), sound, 0.4f, 1.15f);
                }

                if (idx >= blocks.size()) {
                    if (onComplete != null) onComplete.run();
                    finish();
                }
            }

            private void finish() {
                activeChains.remove(player.getUniqueId());
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void rollLeafBonus(Player player, Location loc, int level, boolean magnet) {
        double gappleChance = plugin.getConfig().getDouble("enchants.deshojador.golden-apple-chance." + level, 0.004 * level);
        double appleChance = plugin.getConfig().getDouble("enchants.deshojador.apple-chance." + level, 0.03 * level);
        double roll = ThreadLocalRandom.current().nextDouble();

        if (roll < gappleChance) {
            deliverItem(player, loc, new ItemStack(Material.GOLDEN_APPLE, 1), magnet);
            loc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, loc, 10, 0.3, 0.3, 0.3, 0.05);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.5f);
            TextUtil.sendActionBar(player, "<gold><bold>🍎 ¡Deshojador " + TextUtil.toRoman(level) + " encontró una Manzana Dorada!</bold></gold>");
        } else if (roll < gappleChance + appleChance) {
            deliverItem(player, loc, new ItemStack(Material.APPLE, 1), magnet);
        }
    }

    private void rollWoodBonus(Player player, Location loc, int level, boolean magnet) {
        double chance = plugin.getConfig().getDouble("enchants.talador.bonus-drop-chance." + level, 0.04 * level);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            Material bonusMat = ThreadLocalRandom.current().nextDouble() < 0.35 ? Material.GOLD_NUGGET : Material.CHARCOAL;
            deliverItem(player, loc, new ItemStack(bonusMat, 1), magnet);
            if (bonusMat == Material.GOLD_NUGGET) {
                loc.getWorld().spawnParticle(Particle.WAX_ON, loc, 4, 0.25, 0.25, 0.25, 0.02);
            }
        }
    }

    private void rollCropBonus(Player player, Location loc, int level, boolean magnet) {
        double chance = plugin.getConfig().getDouble("enchants.cosechador.bonus-drop-chance." + level, 0.02 * level);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            boolean golden = ThreadLocalRandom.current().nextDouble() < 0.45;
            deliverItem(player, loc, new ItemStack(golden ? Material.GOLDEN_CARROT : Material.BONE_MEAL, 1), magnet);
            if (golden) {
                loc.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc, 6, 0.25, 0.25, 0.25, 0.02);
                TextUtil.sendActionBar(player, "<yellow>🥕 ¡Cosechador " + TextUtil.toRoman(level) + " dio una Zanahoria Dorada!</yellow>");
            }
        }
    }

    private void deliverItem(Player player, Location loc, ItemStack stack, boolean magnet) {
        if (magnet) {
            Map<Integer, ItemStack> left = player.getInventory().addItem(stack);
            for (ItemStack rem : left.values()) {
                loc.getWorld().dropItemNaturally(loc, rem);
            }
        } else {
            loc.getWorld().dropItemNaturally(loc, stack);
        }
    }

    private void harvestAndReplant(Player player, Block crop, ItemStack tool, boolean magnet, int level) {
        Material cropType = crop.getType();
        Location center = crop.getLocation().add(0.5, 0.5, 0.5);
        Collection<ItemStack> drops = crop.getDrops(tool, player);
        for (ItemStack drop : drops) {
            deliverItem(player, center, drop, magnet);
        }
        rollCropBonus(player, center, level, magnet);

        crop.setType(cropType);
        if (crop.getBlockData() instanceof Ageable ageable) {
            ageable.setAge(0);
            crop.setBlockData(ageable);
        }
        crop.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, crop.getLocation().add(0.5, 0.3, 0.5), 2, 0.2, 0.1, 0.2);
    }

    private List<Block> findConnected(Block origin, int limit, java.util.function.Predicate<Block> matcher) {
        List<Block> result = new ArrayList<>(limit);
        Set<Block> visited = new HashSet<>();
        Queue<Block> queue = new ArrayDeque<>();
        visited.add(origin);
        queue.add(origin);

        while (!queue.isEmpty() && result.size() < limit) {
            Block current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block next = current.getRelative(dx, dy, dz);
                        if (visited.contains(next) || !matcher.test(next)) continue;
                        visited.add(next);
                        result.add(next);
                        queue.add(next);
                        if (result.size() >= limit) return result;
                    }
                }
            }
        }
        return result;
    }

    private boolean consumeDurabilitySafely(ItemStack tool) {
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof Damageable dmg) || meta.isUnbreakable()) return true;
        int max = tool.getType().getMaxDurability();
        if (max <= 0) return true;
        if (dmg.getDamage() >= max - 1) return false;

        int unbreaking = tool.getEnchantmentLevel(Enchantment.UNBREAKING);
        if (unbreaking == 0 || ThreadLocalRandom.current().nextInt(unbreaking + 1) == 0) {
            dmg.setDamage(dmg.getDamage() + 1);
            tool.setItemMeta(meta);
        }
        return true;
    }

    private boolean isMatureCrop(Block block) {
        return switch (block.getType()) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART ->
                block.getBlockData() instanceof Ageable a && a.getAge() >= a.getMaximumAge();
            default -> false;
        };
    }

    private boolean isOre(Material mat) {
        String n = mat.name();
        return n.endsWith("_ORE") || mat == Material.ANCIENT_DEBRIS;
    }

    private boolean isIngot(Material mat) {
        return mat == Material.IRON_INGOT || mat == Material.GOLD_INGOT || mat == Material.COPPER_INGOT || mat == Material.NETHERITE_SCRAP;
    }

    private Material smeltResult(Material input) {
        return switch (input) {
            case RAW_IRON -> Material.IRON_INGOT;
            case RAW_GOLD -> Material.GOLD_INGOT;
            case RAW_COPPER -> Material.COPPER_INGOT;
            case COBBLESTONE -> Material.STONE;
            case COBBLED_DEEPSLATE -> Material.DEEPSLATE;
            case SAND, RED_SAND -> Material.GLASS;
            case ANCIENT_DEBRIS -> Material.NETHERITE_SCRAP;
            default -> null;
        };
    }

    private Material saplingForLog(Material log) {
        return switch (log) {
            case OAK_LOG -> Material.OAK_SAPLING;
            case SPRUCE_LOG -> Material.SPRUCE_SAPLING;
            case BIRCH_LOG -> Material.BIRCH_SAPLING;
            case JUNGLE_LOG -> Material.JUNGLE_SAPLING;
            case ACACIA_LOG -> Material.ACACIA_SAPLING;
            case DARK_OAK_LOG -> Material.DARK_OAK_SAPLING;
            case CHERRY_LOG -> Material.CHERRY_SAPLING;
            case MANGROVE_LOG -> Material.MANGROVE_PROPAGULE;
            case PALE_OAK_LOG -> Material.PALE_OAK_SAPLING;
            default -> null;
        };
    }

    private boolean isSoilForSapling(Material mat) {
        return mat == Material.DIRT || mat == Material.GRASS_BLOCK || mat == Material.PODZOL || mat == Material.COARSE_DIRT || mat == Material.ROOTED_DIRT;
    }
}
