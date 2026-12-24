package com.slaratro.trajano.enchants.listener;

import com.slaratro.trajano.core.PlacedBlockTracker;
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
 * Ejecuta los efectos de Deshojador, Talador, Fundición, Imán, Cosechador y Veta.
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
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        EnchantManager em = plugin.getEnchantManager();

        // 1. DESHOJADOR (Azadas -> Hojas naturales en cascada)
        int deshojadorLvl = em.getLevel(tool, CustomEnchantType.DESHOJADOR);
        if (deshojadorLvl > 0 && em.isEnabled(CustomEnchantType.DESHOJADOR)
            && !player.isSneaking()
            && !activeChains.contains(player.getUniqueId())
            && Tag.ITEMS_HOES.isTagged(tool.getType())
            && Tag.LEAVES.isTagged(block.getType())) {

            int limit = plugin.getConfig().getInt("enchants.deshojador.max-blocks." + deshojadorLvl, 24 * deshojadorLvl);
            List<Block> leaves = findConnected(block, limit, b ->
                Tag.LEAVES.isTagged(b.getType())
                    && !(b.getBlockData() instanceof Leaves leafData && leafData.isPersistent())
            );
            if (!leaves.isEmpty()) {
                runStaggeredBreak(player, leaves, tool, Sound.BLOCK_AZALEA_LEAVES_BREAK, false, null);
            }
            return;
        }

        // 2. TALADOR (Hachas -> Troncos naturales de árboles; reemplaza Timber)
        int taladorLvl = em.getLevel(tool, CustomEnchantType.TALADOR);
        if (taladorLvl > 0 && em.isEnabled(CustomEnchantType.TALADOR)
            && !wasPlacedByPlayer
            && !player.isSneaking()
            && !activeChains.contains(player.getUniqueId())
            && Tag.ITEMS_AXES.isTagged(tool.getType())
            && Tag.LOGS.isTagged(block.getType())) {

            Material logType = block.getType();
            int limit = plugin.getConfig().getInt("enchants.talador.max-blocks." + taladorLvl, 20 * taladorLvl);
            List<Block> logs = findConnected(block, limit, b ->
                b.getType() == logType && !placedTracker.isPlaced(b)
            );
            Material saplingToReplant = taladorLvl >= 3 ? saplingForLog(logType) : null;
            if (!logs.isEmpty()) {
                runStaggeredBreak(player, logs, tool, Sound.BLOCK_WOOD_BREAK, false, saplingToReplant != null ? () -> {
                    Block below = block.getRelative(BlockFace.DOWN);
                    if (block.getType() == Material.AIR && isSoilForSapling(below.getType())) {
                        block.setType(saplingToReplant);
                    }
                } : null);
            }
            return;
        }

        // 3. COSECHADOR (Azadas -> Cultivos maduros 3x3 o 5x5 + replantado automático)
        int cosechadorLvl = em.getLevel(tool, CustomEnchantType.COSECHADOR);
        if (cosechadorLvl > 0 && em.isEnabled(CustomEnchantType.COSECHADOR)
            && !player.isSneaking()
            && Tag.ITEMS_HOES.isTagged(tool.getType())
            && isMatureCrop(block)) {

            int radius = cosechadorLvl >= 2 ? 2 : 1;
            boolean hasMagnet = em.getLevel(tool, CustomEnchantType.IMAN) > 0;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    Block target = block.getRelative(dx, 0, dz);
                    if (isMatureCrop(target) && consumeDurabilitySafely(tool)) {
                        harvestAndReplant(player, target, tool, hasMagnet);
                    }
                }
            }
            // También replantamos el bloque central un tick después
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

        // 4. VETA (Picos -> VeinMiner en minerales conectados)
        int vetaLvl = em.getLevel(tool, CustomEnchantType.VETA);
        if (vetaLvl > 0 && em.isEnabled(CustomEnchantType.VETA)
            && !wasPlacedByPlayer
            && !player.isSneaking()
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
                runStaggeredBreak(player, ores, tool, Sound.BLOCK_STONE_BREAK, hasSmelt, null);
            }
        }
    }

    /**
     * FUNDICIÓN + IMÁN aplicados a los drops del bloque roto por el jugador.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDropItem(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() == Material.AIR || !tool.hasItemMeta()) return;

        EnchantManager em = plugin.getEnchantManager();
        boolean hasSmelt = em.getLevel(tool, CustomEnchantType.FUNDICION) > 0
            && em.isEnabled(CustomEnchantType.FUNDICION)
            && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) == 0;
        boolean hasMagnet = em.getLevel(tool, CustomEnchantType.IMAN) > 0
            && em.isEnabled(CustomEnchantType.IMAN);

        if (!hasSmelt && !hasMagnet) return;

        Location loc = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
        Iterator<Item> it = event.getItems().iterator();
        boolean smeltedAny = false;

        while (it.hasNext()) {
            Item droppedEntity = it.next();
            ItemStack stack = droppedEntity.getItemStack();

            if (hasSmelt) {
                Material smelted = smeltResult(stack.getType());
                if (smelted != null) {
                    stack = new ItemStack(smelted, stack.getAmount());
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
     * IMÁN en armas: entrega drops de entidades directo al inventario del asesino.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;

        ItemStack weapon = killer.getInventory().getItemInMainHand();
        if (plugin.getEnchantManager().getLevel(weapon, CustomEnchantType.IMAN) <= 0
            || !plugin.getEnchantManager().isEnabled(CustomEnchantType.IMAN)) {
            return;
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
        Runnable onComplete
    ) {
        boolean hasMagnet = plugin.getEnchantManager().getLevel(initialTool, CustomEnchantType.IMAN) > 0
            && plugin.getEnchantManager().isEnabled(CustomEnchantType.IMAN);
        int perTick = Math.max(4, plugin.getConfig().getInt("general.blocks-per-tick", 12));

        activeChains.add(player.getUniqueId());
        new BukkitRunnable() {
            private int idx = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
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

                    Collection<ItemStack> drops = target.getDrops(currentTool, player);
                    target.getWorld().spawnParticle(
                        Particle.BLOCK,
                        target.getLocation().add(0.5, 0.5, 0.5),
                        4, 0.25, 0.25, 0.25,
                        target.getBlockData()
                    );
                    target.setType(Material.AIR, true);

                    for (ItemStack drop : drops) {
                        ItemStack finalDrop = drop;
                        if (smelt && currentTool.getEnchantmentLevel(Enchantment.SILK_TOUCH) == 0) {
                            Material smelted = smeltResult(drop.getType());
                            if (smelted != null) {
                                finalDrop = new ItemStack(smelted, drop.getAmount());
                            }
                        }
                        if (hasMagnet) {
                            Map<Integer, ItemStack> left = player.getInventory().addItem(finalDrop);
                            for (ItemStack rem : left.values()) {
                                target.getWorld().dropItemNaturally(target.getLocation().add(0.5, 0.5, 0.5), rem);
                            }
                        } else {
                            target.getWorld().dropItemNaturally(target.getLocation().add(0.5, 0.5, 0.5), finalDrop);
                        }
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

    private void harvestAndReplant(Player player, Block crop, ItemStack tool, boolean magnet) {
        Material cropType = crop.getType();
        Collection<ItemStack> drops = crop.getDrops(tool, player);
        for (ItemStack drop : drops) {
            if (magnet) {
                Map<Integer, ItemStack> left = player.getInventory().addItem(drop);
                for (ItemStack rem : left.values()) {
                    crop.getWorld().dropItemNaturally(crop.getLocation().add(0.5, 0.5, 0.5), rem);
                }
            } else {
                crop.getWorld().dropItemNaturally(crop.getLocation().add(0.5, 0.5, 0.5), drop);
            }
        }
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
