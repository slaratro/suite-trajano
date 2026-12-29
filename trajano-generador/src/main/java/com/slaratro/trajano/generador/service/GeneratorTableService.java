package com.slaratro.trajano.generador.service;

import com.slaratro.trajano.generador.TrajanoGeneradorPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tabla ponderada de probabilidades para generadores de cobblestone/stone,
 * con soporte de porcentajes diferenciados por mundo (Survival vs SkyBlock).
 */
public final class GeneratorTableService {

    public record DropEntry(Material material, double weight, double percent) {}

    private record WeightedTable(List<DropEntry> entries, double totalWeight) {
        Material roll(boolean isStoneGen) {
            if (entries.isEmpty() || totalWeight <= 0) {
                return isStoneGen ? Material.STONE : Material.COBBLESTONE;
            }
            double r = ThreadLocalRandom.current().nextDouble(totalWeight);
            double acc = 0.0;
            for (DropEntry e : entries) {
                acc += e.weight();
                if (r <= acc) {
                    if (isStoneGen && e.material() == Material.COBBLESTONE) {
                        return Material.STONE;
                    }
                    return e.material();
                }
            }
            return isStoneGen ? Material.STONE : Material.COBBLESTONE;
        }
    }

    private final TrajanoGeneradorPlugin plugin;
    private WeightedTable defaultTable = new WeightedTable(List.of(), 0.0);
    private final Map<String, WeightedTable> worldTables = new HashMap<>();

    public GeneratorTableService(TrajanoGeneradorPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        worldTables.clear();
        defaultTable = parseSection(plugin.getConfig().getConfigurationSection("default-weights"));

        ConfigurationSection worldsSec = plugin.getConfig().getConfigurationSection("worlds");
        if (worldsSec != null) {
            for (String worldName : worldsSec.getKeys(false)) {
                WeightedTable wt = parseSection(worldsSec.getConfigurationSection(worldName));
                if (!wt.entries().isEmpty()) {
                    worldTables.put(worldName, wt);
                }
            }
        }
        plugin.getLogger().info("Cargada tabla base con " + defaultTable.entries().size()
            + " bloques y " + worldTables.size() + " tabla(s) por mundo.");
    }

    private WeightedTable parseSection(ConfigurationSection sec) {
        if (sec == null) return new WeightedTable(List.of(), 0.0);
        Map<Material, Double> raw = new java.util.LinkedHashMap<>();
        double total = 0.0;
        for (String key : sec.getKeys(false)) {
            Material mat = Material.matchMaterial(key);
            double w = sec.getDouble(key, 0.0);
            if (mat != null && mat.isBlock() && w > 0) {
                raw.put(mat, w);
                total += w;
            }
        }
        List<DropEntry> entries = new ArrayList<>(raw.size());
        for (Map.Entry<Material, Double> e : raw.entrySet()) {
            double pct = total > 0 ? (e.getValue() / total) * 100.0 : 0.0;
            entries.add(new DropEntry(e.getKey(), e.getValue(), pct));
        }
        return new WeightedTable(entries, total);
    }

    public Material roll(String worldName, boolean isStoneGen) {
        WeightedTable table = worldTables.getOrDefault(worldName, defaultTable);
        return table.roll(isStoneGen);
    }

    public List<DropEntry> getEntriesForWorld(String worldName) {
        return worldTables.getOrDefault(worldName, defaultTable).entries();
    }

    public static boolean isRareMaterial(Material mat) {
        return switch (mat) {
            case DIAMOND_ORE, EMERALD_ORE, ANCIENT_DEBRIS,
                 COAL_BLOCK, IRON_BLOCK, GOLD_BLOCK, DIAMOND_BLOCK, EMERALD_BLOCK -> true;
            default -> false;
        };
    }

    public static boolean isFullMineralBlock(Material mat) {
        return mat.name().endsWith("_BLOCK") || mat == Material.ANCIENT_DEBRIS;
    }
}
