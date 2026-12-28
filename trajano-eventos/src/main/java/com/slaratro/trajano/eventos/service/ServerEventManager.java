package com.slaratro.trajano.eventos.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import com.slaratro.trajano.eventos.model.EventType;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Orquesta eventos automáticos globales (Fiebre del Oro, Torneo de Pesca, Supply Drop, Lluvia de XP).
 */
public final class ServerEventManager {

    private static final List<String> ENCHANT_POOL = List.of(
        "deshojador", "talador", "fundicion", "iman", "cosechador", "veta"
    );

    private final TrajanoEventosPlugin plugin;
    private EventType activeEvent = null;
    private int remainingSeconds = 0;
    private int totalDurationSeconds = 0;
    private BossBar globalBar;
    private BukkitTask activeTickTask;
    private BukkitTask schedulerTask;

    // Estado Torneo de Pesca: UUID -> peso máximo capturado (kg)
    private final Map<UUID, Double> fishingScores = new ConcurrentHashMap<>();
    // Estado Supply Drop: ubicación del cofre activo
    private Location supplyDropLocation = null;

    public ServerEventManager(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
    }

    public void startScheduler() {
        stopScheduler();
        if (!plugin.getConfig().getBoolean("scheduler.enabled", true)) return;
        long intervalTicks = Math.max(5, plugin.getConfig().getLong("scheduler.interval-minutes", 90L)) * 60L * 20L;
        schedulerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (activeEvent != null) return;
            int minPlayers = plugin.getConfig().getInt("scheduler.min-players", 1);
            if (Bukkit.getOnlinePlayers().size() < minPlayers) return;
            EventType[] values = EventType.values();
            startEvent(values[ThreadLocalRandom.current().nextInt(values.length)]);
        }, intervalTicks, intervalTicks);
    }

    public void stopScheduler() {
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
    }

    public boolean startEvent(EventType type) {
        if (activeEvent != null) {
            stopActiveEvent(false);
        }

        this.activeEvent = type;
        this.fishingScores.clear();
        this.supplyDropLocation = null;

        this.totalDurationSeconds = switch (type) {
            case FIEBRE_ORO -> plugin.getConfig().getInt("events.fiebre-oro.duration-seconds", 600);
            case TORNEO_PESCA -> plugin.getConfig().getInt("events.torneo-pesca.duration-seconds", 480);
            case SUPPLY_DROP -> plugin.getConfig().getInt("events.supply-drop.duration-seconds", 600);
            case LLUVIA_XP -> plugin.getConfig().getInt("events.lluvia-xp.duration-seconds", 600);
        };
        this.remainingSeconds = totalDurationSeconds;

        String extraAnnouncement = "";
        if (type == EventType.SUPPLY_DROP) {
            supplyDropLocation = spawnSupplyDropChest();
            if (supplyDropLocation == null) {
                this.activeEvent = null;
                return false;
            }
            extraAnnouncement = " <yellow><bold>Coordenadas: X=" + supplyDropLocation.getBlockX()
                + " Y=" + supplyDropLocation.getBlockY()
                + " Z=" + supplyDropLocation.getBlockZ() + "</bold></yellow>";
        }

        globalBar = BossBar.bossBar(TextUtil.parse(formatBarText()), 1.0f, type.getBarColor(), BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(globalBar);
            p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.5f, 1.1f);
            TextUtil.sendTitle(p, type.getStyledTitle(), "<gray>¡Evento activo en Trajano!</gray>");
        }

        Bukkit.broadcast(TextUtil.prefixed(type.getStyledTitle() + " <gray>— " + type.getAnnouncement() + "</gray>" + extraAnnouncement));

        activeTickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickActiveEvent, 20L, 20L);
        return true;
    }

    private void tickActiveEvent() {
        if (activeEvent == null) return;
        remainingSeconds--;

        if (supplyDropLocation != null && supplyDropLocation.getWorld() != null) {
            Location beam = supplyDropLocation.clone().add(0.5, 1.2, 0.5);
            supplyDropLocation.getWorld().spawnParticle(Particle.FIREWORK, beam, 8, 0.3, 1.5, 0.3, 0.03);
            supplyDropLocation.getWorld().spawnParticle(Particle.END_ROD, beam, 5, 0.2, 3.0, 0.2, 0.01);
        }

        if (globalBar != null) {
            globalBar.name(TextUtil.parse(formatBarText()));
            globalBar.progress(Math.max(0.0f, Math.min(1.0f, (float) remainingSeconds / Math.max(1, totalDurationSeconds))));
        }

        if (remainingSeconds <= 0) {
            stopActiveEvent(true);
        }
    }

    public void stopActiveEvent(boolean naturalEnd) {
        if (activeTickTask != null) {
            activeTickTask.cancel();
            activeTickTask = null;
        }
        if (globalBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(globalBar);
            }
            globalBar = null;
        }

        EventType finished = activeEvent;
        activeEvent = null;

        if (finished == EventType.TORNEO_PESCA && naturalEnd) {
            finishFishingTournament();
        } else if (finished == EventType.SUPPLY_DROP && supplyDropLocation != null) {
            Block b = supplyDropLocation.getBlock();
            if (b.getType() == Material.CHEST) b.setType(Material.AIR);
            if (naturalEnd) {
                Bukkit.broadcast(TextUtil.prefixed("<gray>El cofre de</gray> <red>Suministros Aéreos</red> <gray>desapareció sin ser reclamado.</gray>"));
            }
            supplyDropLocation = null;
        } else if (finished != null && naturalEnd) {
            Bukkit.broadcast(TextUtil.prefixed(finished.getStyledTitle() + " <gray>ha finalizado. ¡Gracias por participar!</gray>"));
        }
        fishingScores.clear();
    }

    public void showBarTo(Player player) {
        if (globalBar != null) {
            player.showBossBar(globalBar);
        }
    }

    public void recordFishingCatch(Player player) {
        if (activeEvent != EventType.TORNEO_PESCA) return;
        double weight = Math.round((1.5 + ThreadLocalRandom.current().nextDouble(28.5)) * 10.0) / 10.0;
        double prev = fishingScores.getOrDefault(player.getUniqueId(), 0.0);
        if (weight > prev) {
            fishingScores.put(player.getUniqueId(), weight);
            TextUtil.playOk(player);
            TextUtil.sendActionBar(player, "<aqua><bold>🎣 ¡Nuevo récord personal!</bold></aqua> <yellow>" + weight + " kg</yellow>");
        } else {
            TextUtil.sendActionBar(player, "<aqua>🎣 Captura:</aqua> <white>" + weight + " kg</white> <dark_gray>(Tu récord: " + prev + " kg)</dark_gray>");
        }
    }

    public boolean tryClaimSupplyDrop(Player player, Block clickedBlock) {
        if (activeEvent != EventType.SUPPLY_DROP || supplyDropLocation == null) return false;
        if (!clickedBlock.getLocation().equals(supplyDropLocation)) return false;

        clickedBlock.setType(Material.AIR);
        supplyDropLocation = null;

        double money = plugin.getConfig().getDouble("events.supply-drop.money-reward", 1200.0);
        if (plugin.getEconomy() != null && money > 0) {
            plugin.getEconomy().depositPlayer(player, money);
        }

        List<ItemStack> loot = List.of(
            new ItemStack(Material.DIAMOND, 6),
            new ItemStack(Material.GOLDEN_APPLE, 4),
            new ItemStack(Material.EXPERIENCE_BOTTLE, 16)
        );
        for (ItemStack item : loot) {
            Map<Integer, ItemStack> left = player.getInventory().addItem(item);
            for (ItemStack rem : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }
        giveRandomEnchantBook(player);

        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 35, 0.6, 0.6, 0.6, 0.1);
        TextUtil.playLevelUp(player);
        Bukkit.broadcast(TextUtil.prefixed(
            "<gold><bold>📦 ¡SUMINISTROS RECLAMADOS!</bold></gold> <yellow>" + player.getName() + "</yellow> <gray>abrió el cofre y ganó <green>$" + TextUtil.formatMoney(money) + "</green>, diamantes y un Libro Encantado!</gray>"
        ));
        stopActiveEvent(false);
        return true;
    }

    private void finishFishingTournament() {
        if (fishingScores.isEmpty()) {
            Bukkit.broadcast(TextUtil.prefixed("<aqua>Torneo de Pesca finalizado sin participantes.</aqua>"));
            return;
        }

        List<Map.Entry<UUID, Double>> ranking = new ArrayList<>(fishingScores.entrySet());
        ranking.sort(Map.Entry.comparingByValue(Comparator.reverseOrder()));

        double[] prizes = {
            plugin.getConfig().getDouble("events.torneo-pesca.prize-first", 1500.0),
            plugin.getConfig().getDouble("events.torneo-pesca.prize-second", 800.0),
            plugin.getConfig().getDouble("events.torneo-pesca.prize-third", 400.0)
        };

        Bukkit.broadcast(TextUtil.prefixed("<aqua><bold>🏆 RESULTADOS DEL TORNEO DE PESCA:</bold></aqua>"));
        for (int i = 0; i < Math.min(3, ranking.size()); i++) {
            UUID uuid = ranking.get(i).getKey();
            double weight = ranking.get(i).getValue();
            double prize = prizes[i];
            Player online = Bukkit.getPlayer(uuid);
            String name = online != null ? online.getName() : Bukkit.getOfflinePlayer(uuid).getName();
            if (name == null) name = uuid.toString().substring(0, 8);

            if (plugin.getEconomy() != null) {
                plugin.getEconomy().depositPlayer(Bukkit.getOfflinePlayer(uuid), prize);
            }
            if (i == 0 && online != null) {
                giveRandomEnchantBook(online);
                TextUtil.playLevelUp(online);
            }
            Bukkit.broadcast(TextUtil.parse(" <yellow>#" + (i + 1) + "</yellow> <white>" + name + "</white> <gray>(" + weight + " kg)</gray> <green>+$" + TextUtil.formatMoney(prize) + "</green>" + (i == 0 ? " <light_purple>+ Libro Custom</light_purple>" : "")));
        }
    }

    private Location spawnSupplyDropChest() {
        String worldName = plugin.getConfig().getString("events.supply-drop.world", "world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;

        int minR = plugin.getConfig().getInt("events.supply-drop.min-radius", 80);
        int maxR = plugin.getConfig().getInt("events.supply-drop.max-radius", 450);
        Location spawn = world.getSpawnLocation();

        for (int attempt = 0; attempt < 25; attempt++) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            double dist = ThreadLocalRandom.current().nextDouble(minR, Math.max(minR + 10, maxR));
            int x = spawn.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
            int z = spawn.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);

            Block highest = world.getHighestBlockAt(x, z);
            Material ground = highest.getType();
            if (!ground.isSolid() || ground == Material.WATER || ground == Material.LAVA || ground == Material.CACTUS) {
                continue;
            }
            Block chestBlock = highest.getRelative(0, 1, 0);
            chestBlock.setType(Material.CHEST);
            return chestBlock.getLocation();
        }
        return null;
    }

    private void giveRandomEnchantBook(Player player) {
        if (Bukkit.getPluginManager().getPlugin("TrajanoEnchants") != null) {
            String ench = ENCHANT_POOL.get(ThreadLocalRandom.current().nextInt(ENCHANT_POOL.size()));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "tenchant dar " + player.getName() + " " + ench + " 1");
        }
    }

    private String formatBarText() {
        if (activeEvent == null) return "";
        String time = formatClock(remainingSeconds);
        if (activeEvent == EventType.SUPPLY_DROP && supplyDropLocation != null) {
            return activeEvent.getStyledTitle() + " <dark_gray>|</dark_gray> <yellow>X:" + supplyDropLocation.getBlockX()
                + " Y:" + supplyDropLocation.getBlockY() + " Z:" + supplyDropLocation.getBlockZ()
                + "</yellow> <dark_gray>|</dark_gray> <white>" + time + "</white>";
        }
        return activeEvent.getStyledTitle() + " <dark_gray>|</dark_gray> <white>Tiempo restante: " + time + "</white>";
    }

    public static String formatClock(int totalSec) {
        int m = Math.max(0, totalSec) / 60;
        int s = Math.max(0, totalSec) % 60;
        return String.format("%02d:%02d", m, s);
    }

    public EventType getActiveEvent() { return activeEvent; }
    public int getRemainingSeconds() { return remainingSeconds; }
    public Location getSupplyDropLocation() { return supplyDropLocation; }
}
