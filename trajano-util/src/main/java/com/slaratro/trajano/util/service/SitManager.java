package com.slaratro.trajano.util.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.util.TrajanoUtilPlugin;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Permite sentarse con /sit o haciendo click derecho con la mano vacía en escaleras,
 * losas inferiores o alfombras. Compatible con Java y Bedrock (Geyser).
 */
public final class SitManager implements Listener {

    private final TrajanoUtilPlugin plugin;
    private final NamespacedKey stairSitPrefKey;
    private final Map<UUID, ArmorStand> activeSeats = new ConcurrentHashMap<>();
    private final Map<UUID, Location> seatBlocks = new ConcurrentHashMap<>();

    public SitManager(TrajanoUtilPlugin plugin) {
        this.plugin = plugin;
        this.stairSitPrefKey = new NamespacedKey(plugin, "stair_sit_disabled");
    }

    public void sitAtFeet(Player player) {
        if (activeSeats.containsKey(player.getUniqueId())) {
            standUp(player);
            return;
        }
        if (player.isInsideVehicle() || player.isSwimming() || player.isGliding()) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No puedes sentarte en este momento.</red>");
            return;
        }
        Block below = player.getLocation().getBlock().getRelative(BlockFace.DOWN);
        if (!below.getType().isSolid() && !player.getLocation().getBlock().getType().isSolid()) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Debes estar sobre un bloque sólido para sentarte.</red>");
            return;
        }

        Location loc = player.getLocation().clone();
        loc.setY(loc.getY() - 0.15);
        spawnSeat(player, loc, below.getLocation());
    }

    public void sitOnBlock(Player player, Block block) {
        if (activeSeats.containsKey(player.getUniqueId()) || player.isInsideVehicle()) return;
        if (!block.getRelative(BlockFace.UP).isPassable()) return;

        double yOffset = 0.50;
        float yaw = player.getLocation().getYaw();

        if (block.getBlockData() instanceof Stairs stairs) {
            if (stairs.getHalf() != Bisected.Half.BOTTOM) return;
            yOffset = 0.45;
            yaw = faceToYaw(stairs.getFacing().getOppositeFace());
        } else if (block.getBlockData() instanceof Slab slab) {
            if (slab.getType() != Slab.Type.BOTTOM) return;
            yOffset = 0.45;
        } else if (Tag.WOOL_CARPETS.isTagged(block.getType())) {
            yOffset = 0.08;
        } else {
            return;
        }

        Location seatLoc = block.getLocation().add(0.5, yOffset, 0.5);
        seatLoc.setYaw(yaw);
        seatLoc.setPitch(0f);
        spawnSeat(player, seatLoc, block.getLocation());
    }

    private void spawnSeat(Player player, Location seatLoc, Location anchorBlockLoc) {
        ArmorStand stand = (ArmorStand) seatLoc.getWorld().spawnEntity(seatLoc, EntityType.ARMOR_STAND);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setMarker(true);
        stand.setSmall(true);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.setPersistent(false);
        stand.setCanPickupItems(false);

        activeSeats.put(player.getUniqueId(), stand);
        seatBlocks.put(player.getUniqueId(), anchorBlockLoc);
        stand.addPassenger(player);
        TextUtil.sendActionBar(player, "<gray>Te sentaste. Pulsa <white>Shift</white> para levantarte.</gray>");
    }

    public void standUp(Player player) {
        ArmorStand seat = activeSeats.remove(player.getUniqueId());
        seatBlocks.remove(player.getUniqueId());
        if (seat != null && !seat.isDead()) {
            seat.eject();
            seat.remove();
        }
    }

    public void toggleStairSit(Player player) {
        byte disabled = player.getPersistentDataContainer()
            .getOrDefault(stairSitPrefKey, PersistentDataType.BYTE, (byte) 0);
        boolean nextDisabled = disabled == 0;
        player.getPersistentDataContainer().set(stairSitPrefKey, PersistentDataType.BYTE, (byte) (nextDisabled ? 1 : 0));
        TextUtil.playClick(player);
        TextUtil.send(player, "<gray>Sentarse con click derecho en escaleras/losas:</gray> "
            + (nextDisabled ? "<red><bold>DESACTIVADO</bold></red>" : "<green><bold>ACTIVADO</bold></green>"));
    }

    public void shutdown() {
        for (ArmorStand stand : activeSeats.values()) {
            if (stand != null && !stand.isDead()) {
                stand.eject();
                stand.remove();
            }
        }
        activeSeats.clear();
        seatBlocks.clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (player.isSneaking() || player.isInsideVehicle()) return;
        if (player.getInventory().getItemInMainHand().getType() != Material.AIR) return;
        if (player.getPersistentDataContainer().getOrDefault(stairSitPrefKey, PersistentDataType.BYTE, (byte) 0) == 1) {
            return;
        }

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        if (clicked.getBlockData() instanceof Stairs || clicked.getBlockData() instanceof Slab || Tag.WOOL_CARPETS.isTagged(clicked.getType())) {
            if (player.getLocation().distanceSquared(clicked.getLocation().add(0.5, 0.5, 0.5)) <= 9.0) {
                sitOnBlock(player, clicked);
            }
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Entity dismounted = event.getDismounted();
        ArmorStand tracked = activeSeats.get(player.getUniqueId());
        if (tracked != null && tracked.getUniqueId().equals(dismounted.getUniqueId())) {
            activeSeats.remove(player.getUniqueId());
            seatBlocks.remove(player.getUniqueId());
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!tracked.isDead()) tracked.remove();
                // Pequeño ajuste hacia arriba para no quedar atrapado dentro de una escalera/losa
                if (player.isOnline()) {
                    Location safe = player.getLocation().clone().add(0, 0.35, 0);
                    if (safe.getBlock().isPassable()) {
                        player.teleport(safe);
                    }
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Location broken = event.getBlock().getLocation();
        for (Map.Entry<UUID, Location> entry : seatBlocks.entrySet()) {
            if (entry.getValue().equals(broken)) {
                Player p = plugin.getServer().getPlayer(entry.getKey());
                if (p != null) standUp(p);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { standUp(event.getPlayer()); }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) { standUp(event.getPlayer()); }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (activeSeats.containsKey(event.getPlayer().getUniqueId())
            && event.getCause() != PlayerTeleportEvent.TeleportCause.UNKNOWN) {
            standUp(event.getPlayer());
        }
    }

    private float faceToYaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }
}
