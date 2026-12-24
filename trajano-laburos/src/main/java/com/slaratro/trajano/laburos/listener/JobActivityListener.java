package com.slaratro.trajano.laburos.listener;

import com.slaratro.trajano.core.PlacedBlockTracker;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Listener principal de pagos de trabajos con protección anti-exploit,
 * cambio rápido contextual y pesca rara (reemplaza FishRewards).
 */
public final class JobActivityListener implements Listener {

    private final TrajanoLaburosPlugin plugin;
    private final PlacedBlockTracker placedTracker;
    private final Map<UUID, Long> lastBuilderPay = new ConcurrentHashMap<>();
    private final Map<String, Long> assassinCooldowns = new ConcurrentHashMap<>();

    public JobActivityListener(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
        this.placedTracker = new PlacedBlockTracker(plugin);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        plugin.getComboService().clear(event.getPlayer());
        plugin.getContractService().unload(uuid);
        plugin.getJobManager().unload(uuid);
        lastBuilderPay.remove(uuid);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;

        // Marcamos el bloque como colocado por jugador para evitar exploit de poner y romper
        placedTracker.markPlaced(event.getBlock());

        long now = System.currentTimeMillis();
        long cd = plugin.getConfig().getLong("general.builder-cooldown-ms", 350L);
        long last = lastBuilderPay.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < cd) return;

        TipoTrabajo active = plugin.getJobManager().getProfile(player.getUniqueId()).getActiveJob();
        if (active == TipoTrabajo.CONSTRUCTOR) {
            lastBuilderPay.put(player.getUniqueId(), now);
            double pay = plugin.getConfig().getDouble("payments.constructor.block-place", 1.5);
            plugin.getJobManager().rewardWork(player, TipoTrabajo.CONSTRUCTOR, pay, 1.2);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;

        Block block = event.getBlock();
        // Anti-exploit: si el bloque fue colocado por un jugador, NO paga dinero ni XP
        if (placedTracker.consumeIfPlaced(block)) {
            return;
        }

        Material mat = block.getType();
        FileConfiguration cfg = plugin.getConfig();

        // 1. Evaluar si corresponde a LEÑADOR
        if (Tag.LOGS.isTagged(mat)) {
            if (plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.LENADOR)) {
                double pay = cfg.getDouble("payments.lenador.log", 6.5);
                plugin.getJobManager().rewardWork(player, TipoTrabajo.LENADOR, pay, 4.0);
            }
            return;
        }

        // 2. Evaluar si corresponde a EXCAVADOR
        double excavPay = getExcavatorPay(mat, cfg);
        if (excavPay > 0) {
            if (plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.EXCAVADOR)) {
                plugin.getJobManager().rewardWork(player, TipoTrabajo.EXCAVADOR, excavPay, Math.max(1.5, excavPay * 1.2));
            }
            return;
        }

        // 3. Evaluar si corresponde a MINERO
        double minerPay = getMinerPay(mat, cfg);
        if (minerPay > 0) {
            if (plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.MINERO)) {
                plugin.getJobManager().rewardWork(player, TipoTrabajo.MINERO, minerPay, Math.max(1.5, minerPay * 0.6));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer.getGameMode() == GameMode.CREATIVE) return;

        FileConfiguration cfg = plugin.getConfig();
        if (event.getEntity() instanceof Player victim) {
            if (victim.getUniqueId().equals(killer.getUniqueId())) return;
            // Anti-farming: misma IP bloqueada y cooldown por víctima
            if (killer.getAddress() != null && victim.getAddress() != null
                && killer.getAddress().getAddress().equals(victim.getAddress().getAddress())) {
                return;
            }
            String pairKey = killer.getUniqueId() + ":" + victim.getUniqueId();
            long cdMs = cfg.getLong("general.assassin-victim-cooldown-seconds", 300L) * 1000L;
            long now = System.currentTimeMillis();
            if (now - assassinCooldowns.getOrDefault(pairKey, 0L) < cdMs) return;

            if (plugin.getJobManager().handleContextualSwitch(killer, TipoTrabajo.ASESINO)) {
                assassinCooldowns.put(pairKey, now);
                double pay = cfg.getDouble("payments.asesino.player-kill", 250.0);
                plugin.getJobManager().rewardWork(killer, TipoTrabajo.ASESINO, pay, 35.0);
            }
            return;
        }

        if (plugin.getJobManager().handleContextualSwitch(killer, TipoTrabajo.CAZADOR)) {
            double pay;
            double xp;
            if (event.getEntity() instanceof Boss) {
                pay = cfg.getDouble("payments.cazador.boss-mob", 450.0);
                xp = 80.0;
            } else if (event.getEntity() instanceof Enemy) {
                pay = cfg.getDouble("payments.cazador.hostile-mob", 22.0);
                xp = 10.0;
            } else {
                pay = cfg.getDouble("payments.cazador.passive-mob", 8.0);
                xp = 4.0;
            }
            plugin.getJobManager().rewardWork(killer, TipoTrabajo.CAZADOR, pay, xp);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;

        boolean isFisher = plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.PESCADOR);
        if (isFisher) {
            double pay = plugin.getConfig().getDouble("payments.pescador.base-catch", 35.0);
            plugin.getJobManager().rewardWork(player, TipoTrabajo.PESCADOR, pay, 15.0);
        }

        // Módulo integrado de Pesca Especial (reemplaza FishRewards)
        if (plugin.getConfig().getBoolean("rare-fishing.enabled", true)) {
            rollRareFish(player, event, isFisher);
        }
    }

    private void rollRareFish(Player player, PlayerFishEvent event, boolean isFisher) {
        FileConfiguration cfg = plugin.getConfig();
        double mult = isFisher ? 1.5 : 1.0;
        double roll = ThreadLocalRandom.current().nextDouble();

        double mythic = cfg.getDouble("rare-fishing.mythic-chance", 0.015) * mult;
        double epic = cfg.getDouble("rare-fishing.epic-chance", 0.06) * mult;
        double rare = cfg.getDouble("rare-fishing.rare-chance", 0.18) * mult;

        String tierName;
        String color;
        double bonus;
        double weight;
        boolean broadcast = false;

        if (roll < mythic) {
            tierName = "MÍTICO";
            color = "<gradient:#f472b6:#a855f7><bold>";
            bonus = cfg.getDouble("rare-fishing.bonuses.mythic", 750.0);
            weight = 18.0 + ThreadLocalRandom.current().nextDouble(22.0);
            broadcast = true;
        } else if (roll < mythic + epic) {
            tierName = "ÉPICO";
            color = "<gold><bold>";
            bonus = cfg.getDouble("rare-fishing.bonuses.epic", 220.0);
            weight = 8.0 + ThreadLocalRandom.current().nextDouble(10.0);
        } else if (roll < mythic + epic + rare) {
            tierName = "RARO";
            color = "<aqua><bold>";
            bonus = cfg.getDouble("rare-fishing.bonuses.rare", 75.0);
            weight = 3.0 + ThreadLocalRandom.current().nextDouble(5.0);
        } else {
            return;
        }

        plugin.getEconomy().depositPlayer(player, bonus);
        String weightStr = String.format("%.1f kg", weight);

        if (event.getCaught() instanceof Item caughtItem) {
            ItemStack stack = caughtItem.getItemStack();
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.displayName(TextUtil.parse(color + "Pez " + tierName + " (" + weightStr + ")"));
                meta.lore(List.of(
                    TextUtil.parse("<gray>Pescado por:</gray> <white>" + player.getName() + "</white>"),
                    TextUtil.parse("<gray>Bono obtenido:</gray> <green>$" + TextUtil.formatMoney(bonus) + "</green>")
                ));
                meta.setEnchantmentGlintOverride(true);
                stack.setItemMeta(meta);
                caughtItem.setItemStack(stack);
            }
        }

        TextUtil.playLevelUp(player);
        TextUtil.send(player, color + "🎣 ¡CAPTURA " + tierName + "! (" + weightStr + ") <green>+$" + TextUtil.formatMoney(bonus) + "</green>");
        if (broadcast) {
            Bukkit.broadcast(TextUtil.prefixed("<yellow>" + player.getName() + "</yellow> <gray>atrapó un</gray> " + color + "Pez MÍTICO de " + weightStr + " <gray>(+$" + TextUtil.formatMoney(bonus) + ")!"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        Player player = event.getEnchanter();
        if (player.getGameMode() == GameMode.CREATIVE) return;
        if (plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.ENCANTADOR)) {
            double pay = plugin.getConfig().getDouble("payments.encantador.enchant", 45.0);
            plugin.getJobManager().rewardWork(player, TipoTrabajo.ENCANTADOR, pay, 18.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (player.getGameMode() == GameMode.CREATIVE) return;
        if (event.getCurrentItem() == null || event.getCurrentItem().getType() == Material.AIR) return;

        if (plugin.getJobManager().getProfile(player.getUniqueId()).getActiveJob() == TipoTrabajo.CRAFTEADOR) {
            double pay = plugin.getConfig().getDouble("payments.crafteador.craft", 4.0);
            plugin.getJobManager().rewardWork(player, TipoTrabajo.CRAFTEADOR, pay, 2.5);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnvil(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (player.getGameMode() == GameMode.CREATIVE) return;
        if (!(event.getInventory() instanceof AnvilInventory)) return;
        if (event.getSlotType() != InventoryType.SlotType.RESULT) return;
        if (event.getCurrentItem() == null || event.getCurrentItem().getType() == Material.AIR) return;

        if (plugin.getJobManager().handleContextualSwitch(player, TipoTrabajo.HERRERO)) {
            double pay = plugin.getConfig().getDouble("payments.herrero.anvil", 35.0);
            plugin.getJobManager().rewardWork(player, TipoTrabajo.HERRERO, pay, 15.0);
        }
    }

    private double getMinerPay(Material mat, FileConfiguration cfg) {
        String name = mat.name();
        if (mat == Material.ANCIENT_DEBRIS) return cfg.getDouble("payments.minero.ancient-debris", 120.0);
        if (name.contains("DIAMOND_ORE") || name.contains("EMERALD_ORE")) return cfg.getDouble("payments.minero.diamond-emerald-ore", 45.0);
        if (name.contains("GOLD_ORE")) return cfg.getDouble("payments.minero.gold-ore", 16.0);
        if (name.contains("IRON_ORE") || name.contains("LAPIS_ORE") || name.contains("REDSTONE_ORE")) return cfg.getDouble("payments.minero.iron-lapis-redstone-ore", 10.0);
        if (name.endsWith("_ORE")) return cfg.getDouble("payments.minero.coal-copper-quartz-ore", 6.0);
        if (mat == Material.OBSIDIAN || mat == Material.CRYING_OBSIDIAN) return cfg.getDouble("payments.minero.obsidian", 20.0);
        if (mat == Material.GLOWSTONE || mat == Material.SHROOMLIGHT) return cfg.getDouble("payments.minero.glowstone", 8.0);
        if (mat == Material.DEEPSLATE || mat == Material.BLACKSTONE || mat == Material.END_STONE) return cfg.getDouble("payments.minero.deepslate", 2.2);
        if (mat == Material.NETHERRACK) return cfg.getDouble("payments.minero.netherrack", 0.8);
        if (mat == Material.STONE || mat == Material.GRANITE || mat == Material.DIORITE || mat == Material.ANDESITE || mat == Material.TUFF || mat == Material.CALCITE || mat == Material.BASALT) {
            return cfg.getDouble("payments.minero.stone", 1.5);
        }
        return 0.0;
    }

    private double getExcavatorPay(Material mat, FileConfiguration cfg) {
        return switch (mat) {
            case DIRT, GRASS_BLOCK, MYCELIUM, PODZOL, COARSE_DIRT, ROOTED_DIRT, MUD -> cfg.getDouble("payments.excavador.dirt-grass", 1.2);
            case SAND, RED_SAND, GRAVEL -> cfg.getDouble("payments.excavador.sand-gravel", 1.8);
            case CLAY, SOUL_SAND, SOUL_SOIL -> cfg.getDouble("payments.excavador.clay-soul", 3.5);
            default -> 0.0;
        };
    }
}
