package com.slaratro.trajano.eventos.listener;

import com.slaratro.trajano.core.PlacedBlockTracker;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import com.slaratro.trajano.eventos.model.EventType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

public final class EventGameplayListener implements Listener {

    private final TrajanoEventosPlugin plugin;
    private final PlacedBlockTracker placedTracker;

    public EventGameplayListener(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
        this.placedTracker = new PlacedBlockTracker(plugin);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getEventManager().showBarTo(player);

        // Recordatorio amigable 3 segundos después de entrar si no reclamó su premio diario
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            if (plugin.getStreakService().canClaimToday(player.getUniqueId())) {
                int day = plugin.getStreakService().getNextClaimableDay(player.getUniqueId());
                Component btn = TextUtil.parse("<gold><bold>[🎁 Reclamar Día " + day + "]</bold></gold>")
                    .clickEvent(ClickEvent.runCommand("/diario"));
                player.sendMessage(TextUtil.prefixed("<gray>¡Tu recompensa diaria está lista! </gray>").append(btn));
            }
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getStreakService().unload(event.getPlayer().getUniqueId());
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
        Block block = event.getBlock();

        // Proteger el cofre de Supply Drop de ser roto sin abrirlo
        if (plugin.getEventManager().getSupplyDropLocation() != null
            && block.getLocation().equals(plugin.getEventManager().getSupplyDropLocation())) {
            event.setCancelled(true);
            plugin.getEventManager().tryClaimSupplyDrop(player, block);
            return;
        }

        if (player.getGameMode() == GameMode.CREATIVE) return;
        if (placedTracker.consumeIfPlaced(block)) return;

        EventType active = plugin.getEventManager().getActiveEvent();
        if (active == EventType.LLUVIA_XP && event.getExpToDrop() > 0) {
            double mult = plugin.getConfig().getDouble("events.lluvia-xp.xp-multiplier", 2.0);
            event.setExpToDrop((int) Math.round(event.getExpToDrop() * mult));
            return;
        }

        if (active == EventType.FIEBRE_ORO && plugin.getEconomy() != null) {
            Material mat = block.getType();
            String name = mat.name();
            double bonus = 0.0;
            if (name.endsWith("_ORE") || mat == Material.ANCIENT_DEBRIS) {
                bonus = plugin.getConfig().getDouble("events.fiebre-oro.bonus-ore-money", 25.0);
                double nuggetChance = plugin.getConfig().getDouble("events.fiebre-oro.gold-nugget-chance", 0.12);
                if (ThreadLocalRandom.current().nextDouble() < nuggetChance) {
                    player.getInventory().addItem(new ItemStack(Material.GOLD_NUGGET, 2));
                }
            } else if (mat == Material.STONE || mat == Material.DEEPSLATE) {
                bonus = plugin.getConfig().getDouble("events.fiebre-oro.bonus-stone-money", 2.0);
            }
            if (bonus > 0) {
                plugin.getEconomy().depositPlayer(player, bonus);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null || clicked.getType() != Material.CHEST) return;

        if (plugin.getEventManager().tryClaimSupplyDrop(event.getPlayer(), clicked)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            plugin.getEventManager().recordFishingCatch(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (plugin.getEventManager().getActiveEvent() == EventType.LLUVIA_XP && event.getDroppedExp() > 0) {
            double mult = plugin.getConfig().getDouble("events.lluvia-xp.xp-multiplier", 2.0);
            event.setDroppedExp((int) Math.round(event.getDroppedExp() * mult));
        }
    }
}
