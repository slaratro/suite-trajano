package com.slaratro.trajano.items.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import com.slaratro.trajano.items.model.CustomItemDef;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Motor nativo de Muebles 3D compuestos usando BlockDisplay + Interaction (Paper 26.3 / 1.21+).
 * 100% persistente en el mundo y visible sin mods en Java y Bedrock.
 */
public final class FurnitureListener implements Listener {

    private final TrajanoItemsPlugin plugin;
    private final NamespacedKey furnitureIdKey;
    private final NamespacedKey groupIdKey;
    private final NamespacedKey lightStateKey;
    private final Map<UUID, ArmorStand> activeSeats = new ConcurrentHashMap<>();

    public FurnitureListener(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
        this.furnitureIdKey = new NamespacedKey(plugin, "furniture_type");
        this.groupIdKey = new NamespacedKey(plugin, "furniture_group");
        this.lightStateKey = new NamespacedKey(plugin, "furniture_lit");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceFurniture(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        CustomItemDef def = plugin.getRegistry().identify(event.getItemInHand());
        if (def == null || def.getCategory() != CustomItemDef.Category.FURNITURE) return;

        event.setCancelled(true);
        Block target = event.getBlockPlaced();
        if (!target.isPassable()) return;

        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack hand = event.getItemInHand();
            hand.setAmount(hand.getAmount() - 1);
        }

        float yaw = snapYaw(player.getLocation().getYaw() + 180f);
        Location base = target.getLocation().add(0.5, 0.0, 0.5);
        base.setYaw(yaw);
        base.setPitch(0f);

        String group = UUID.randomUUID().toString();
        spawnFurnitureModel(def, base, group);

        // Hitbox de interacción (invisible, clickeable para usar o recoger)
        Interaction hitbox = (Interaction) base.getWorld().spawnEntity(base, EntityType.INTERACTION);
        hitbox.setInteractionWidth(0.95f);
        hitbox.setInteractionHeight(def == CustomItemDef.LAMPARA_MAGICA ? 1.4f : 1.0f);
        hitbox.setResponsive(true);
        hitbox.getPersistentDataContainer().set(furnitureIdKey, PersistentDataType.STRING, def.getId());
        hitbox.getPersistentDataContainer().set(groupIdKey, PersistentDataType.STRING, group);
        hitbox.getPersistentDataContainer().set(lightStateKey, PersistentDataType.BYTE, (byte) 1);

        if (def == CustomItemDef.LAMPARA_MAGICA) {
            setLightBlock(target, 15);
        }

        base.getWorld().playSound(base, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.0f);
        TextUtil.sendActionBar(player, "<green>Colocaste</green> " + def.getDisplayName() + " <dark_gray>(Shift + Click Der para recoger)</dark_gray>");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractFurniture(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Interaction hitbox)) return;

        PersistentDataContainer pdc = hitbox.getPersistentDataContainer();
        String id = pdc.get(furnitureIdKey, PersistentDataType.STRING);
        String group = pdc.get(groupIdKey, PersistentDataType.STRING);
        if (id == null || group == null) return;

        CustomItemDef def = CustomItemDef.fromId(id);
        if (def == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        // Shift + Click Derecho -> recoger mueble limpio
        if (player.isSneaking()) {
            removeFurnitureGroup(hitbox, group, def);
            Map<Integer, ItemStack> left = player.getInventory().addItem(plugin.getRegistry().createItem(def));
            for (ItemStack rem : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
            player.playSound(player.getLocation(), Sound.BLOCK_WOOD_BREAK, 0.8f, 1.1f);
            TextUtil.sendActionBar(player, "<yellow>Recogiste</yellow> " + def.getDisplayName());
            return;
        }

        // Acción interactiva según tipo de mueble
        switch (def) {
            case SILLON_REAL -> sitOnFurniture(player, hitbox.getLocation());
            case LAMPARA_MAGICA -> {
                byte lit = pdc.getOrDefault(lightStateKey, PersistentDataType.BYTE, (byte) 1);
                boolean nextLit = lit == 0;
                pdc.set(lightStateKey, PersistentDataType.BYTE, (byte) (nextLit ? 1 : 0));
                Block b = hitbox.getLocation().getBlock();
                if (nextLit) {
                    setLightBlock(b, 15);
                    b.getWorld().spawnParticle(Particle.END_ROD, hitbox.getLocation().add(0, 1.2, 0), 12, 0.2, 0.2, 0.2, 0.03);
                    player.playSound(hitbox.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
                    TextUtil.sendActionBar(player, "<aqua>🏮 Lámpara Mágica encendida</aqua>");
                } else {
                    if (b.getType() == Material.LIGHT) b.setType(Material.AIR);
                    player.playSound(hitbox.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.2f);
                    TextUtil.sendActionBar(player, "<gray>🏮 Lámpara Mágica apagada</gray>");
                }
            }
            case COFRE_TESORO -> {
                player.playSound(hitbox.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.8f, 1.1f);
                player.openInventory(player.getEnderChest());
            }
            case MESA_ROBLE -> TextUtil.sendActionBar(player, "<gray>Mesa de Roble (Shift + Click Der para recoger)</gray>");
            default -> {}
        }
    }

    private void spawnFurnitureModel(CustomItemDef def, Location base, String group) {
        switch (def) {
            case SILLON_REAL -> {
                // Base roja + respaldo + reposabrazos con BlockDisplays escalados
                spawnPart(base, group, Material.RED_WOOL, -0.45f, 0.0f, -0.40f, 0.90f, 0.42f, 0.80f);
                spawnPart(base, group, Material.RED_WOOL, -0.45f, 0.42f, -0.40f, 0.90f, 0.65f, 0.20f);
                spawnPart(base, group, Material.DARK_OAK_PLANKS, -0.52f, 0.0f, -0.42f, 0.12f, 0.62f, 0.84f);
                spawnPart(base, group, Material.DARK_OAK_PLANKS, 0.40f, 0.0f, -0.42f, 0.12f, 0.62f, 0.84f);
            }
            case MESA_ROBLE -> {
                // Pata central + tablero superior amplio
                spawnPart(base, group, Material.DARK_OAK_LOG, -0.14f, 0.0f, -0.14f, 0.28f, 0.78f, 0.28f);
                spawnPart(base, group, Material.DARK_OAK_PLANKS, -0.55f, 0.78f, -0.55f, 1.10f, 0.14f, 1.10f);
            }
            case LAMPARA_MAGICA -> {
                spawnPart(base, group, Material.DEEPSLATE_TILES, -0.20f, 0.0f, -0.20f, 0.40f, 0.15f, 0.40f);
                spawnPart(base, group, Material.IRON_BARS, -0.08f, 0.15f, -0.08f, 0.16f, 0.95f, 0.16f);
                spawnPart(base, group, Material.SEA_LANTERN, -0.22f, 1.05f, -0.22f, 0.44f, 0.44f, 0.44f);
            }
            case COFRE_TESORO -> {
                spawnPart(base, group, Material.DARK_OAK_PLANKS, -0.42f, 0.0f, -0.34f, 0.84f, 0.62f, 0.68f);
                spawnPart(base, group, Material.GOLD_BLOCK, -0.44f, 0.48f, -0.36f, 0.88f, 0.10f, 0.72f);
                spawnPart(base, group, Material.GOLD_BLOCK, -0.09f, 0.34f, 0.31f, 0.18f, 0.22f, 0.08f);
            }
            default -> {}
        }
    }

    private void spawnPart(Location base, String group, Material mat, float tx, float ty, float tz, float sx, float sy, float sz) {
        BlockDisplay display = (BlockDisplay) base.getWorld().spawnEntity(base, EntityType.BLOCK_DISPLAY);
        display.setBlock(Bukkit.createBlockData(mat));
        display.setTransformation(new Transformation(
            new Vector3f(tx, ty, tz),
            new AxisAngle4f(),
            new Vector3f(sx, sy, sz),
            new AxisAngle4f()
        ));
        display.getPersistentDataContainer().set(groupIdKey, PersistentDataType.STRING, group);
    }

    private void removeFurnitureGroup(Interaction hitbox, String group, CustomItemDef def) {
        if (def == CustomItemDef.LAMPARA_MAGICA) {
            Block b = hitbox.getLocation().getBlock();
            if (b.getType() == Material.LIGHT) b.setType(Material.AIR);
        }
        List<Entity> toRemove = new ArrayList<>();
        for (Entity e : hitbox.getNearbyEntities(2.0, 2.5, 2.0)) {
            if (group.equals(e.getPersistentDataContainer().get(groupIdKey, PersistentDataType.STRING))) {
                toRemove.add(e);
            }
        }
        for (Entity e : toRemove) e.remove();
        hitbox.remove();
    }

    private void sitOnFurniture(Player player, Location loc) {
        if (player.isInsideVehicle()) return;
        Location seat = loc.clone().add(0, 0.38, 0);
        ArmorStand stand = (ArmorStand) seat.getWorld().spawnEntity(seat, EntityType.ARMOR_STAND);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setMarker(true);
        stand.setSmall(true);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.setPersistent(false);
        activeSeats.put(player.getUniqueId(), stand);
        stand.addPassenger(player);
        TextUtil.sendActionBar(player, "<gold>🛋 Te sentaste en el Sillón Real (Shift para levantarte)</gold>");
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ArmorStand seat = activeSeats.get(player.getUniqueId());
        if (seat != null && seat.getUniqueId().equals(event.getDismounted().getUniqueId())) {
            activeSeats.remove(player.getUniqueId());
            Bukkit.getScheduler().runTask(plugin, () -> { if (!seat.isDead()) seat.remove(); });
        }
    }

    public void shutdown() {
        for (ArmorStand s : activeSeats.values()) {
            if (s != null && !s.isDead()) { s.eject(); s.remove(); }
        }
        activeSeats.clear();
    }

    private void setLightBlock(Block block, int level) {
        block.setType(Material.LIGHT);
        if (block.getBlockData() instanceof Levelled l) {
            l.setLevel(level);
            block.setBlockData(l);
        }
    }

    private float snapYaw(float yaw) {
        return Math.round(yaw / 90f) * 90f;
    }
}
