package com.slaratro.trajano.laburos.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.DailyContract;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Genera y gestiona 3 Contratos Diarios por jugador para incentivar el regreso diario.
 */
public final class ContractService {

    private record ContractTemplate(TipoTrabajo job, String title, int minTarget, int maxTarget) {}

    private static final List<ContractTemplate> POOL = List.of(
        new ContractTemplate(TipoTrabajo.MINERO, "Pica bloques o minerales", 40, 96),
        new ContractTemplate(TipoTrabajo.LENADOR, "Tala troncos de árboles", 20, 48),
        new ContractTemplate(TipoTrabajo.EXCAVADOR, "Excava tierra, arena o grava", 40, 80),
        new ContractTemplate(TipoTrabajo.CONSTRUCTOR, "Coloca bloques construyendo", 48, 120),
        new ContractTemplate(TipoTrabajo.PESCADOR, "Atrapa peces en el agua", 5, 12),
        new ContractTemplate(TipoTrabajo.CAZADOR, "Elimina criaturas o monstruos", 10, 25),
        new ContractTemplate(TipoTrabajo.CRAFTEADOR, "Fabrica objetos en mesa", 12, 30),
        new ContractTemplate(TipoTrabajo.ENCANTADOR, "Encanta objetos en la mesa", 2, 5),
        new ContractTemplate(TipoTrabajo.HERRERO, "Forja o repara en el yunque", 2, 5)
    );

    private final TrajanoLaburosPlugin plugin;
    private final Map<UUID, LocalDate> loadedDates = new ConcurrentHashMap<>();
    private final Map<UUID, List<DailyContract>> cache = new ConcurrentHashMap<>();

    public ContractService(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    public List<DailyContract> getContracts(UUID uuid) {
        LocalDate today = LocalDate.now();
        if (!today.equals(loadedDates.get(uuid))) {
            List<DailyContract> loaded = plugin.getDatabase().loadContracts(uuid, today);
            if (loaded.isEmpty()) {
                loaded = generateForToday();
                plugin.getDatabase().saveContractsAsync(uuid, today, loaded);
            }
            loadedDates.put(uuid, today);
            cache.put(uuid, loaded);
        }
        return cache.getOrDefault(uuid, List.of());
    }

    public void recordProgress(Player player, TipoTrabajo job, int amount) {
        if (!plugin.getConfig().getBoolean("daily-contracts.enabled", true)) return;
        List<DailyContract> contracts = getContracts(player.getUniqueId());
        boolean changed = false;

        for (DailyContract contract : contracts) {
            if (!contract.isCompleted() && contract.getJob() == job) {
                changed = true;
                if (contract.increment(amount)) {
                    // Contrato completado!
                    plugin.getEconomy().depositPlayer(player, contract.getRewardMoney());
                    plugin.getJobManager().addGlobalXp(player, contract.getRewardGlobalXp());
                    TextUtil.playLevelUp(player);
                    TextUtil.sendTitle(
                        player,
                        "<gradient:#34d399:#10b981><bold>¡CONTRATO COMPLETADO!</bold></gradient>",
                        "<yellow>+$" + TextUtil.formatMoney(contract.getRewardMoney()) + "</yellow> <gray>y</gray> <aqua>+" + (int) contract.getRewardGlobalXp() + " XP Global</aqua>"
                    );
                    TextUtil.send(player, "<green>Completaste tu contrato diario:</green> <white>" + contract.getTitle() + "</white>");
                }
            }
        }

        if (changed) {
            plugin.getDatabase().saveContractsAsync(player.getUniqueId(), LocalDate.now(), contracts);
        }
    }

    public int countCompleted(UUID uuid) {
        int count = 0;
        for (DailyContract c : getContracts(uuid)) {
            if (c.isCompleted()) count++;
        }
        return count;
    }

    public void unload(UUID uuid) {
        List<DailyContract> contracts = cache.remove(uuid);
        LocalDate date = loadedDates.remove(uuid);
        if (contracts != null && date != null) {
            plugin.getDatabase().saveContractsSync(uuid, date, contracts);
        }
    }

    private List<DailyContract> generateForToday() {
        List<ContractTemplate> shuffled = new ArrayList<>(POOL);
        Collections.shuffle(shuffled);
        double minMoney = plugin.getConfig().getDouble("daily-contracts.reward-money-min", 250.0);
        double maxMoney = plugin.getConfig().getDouble("daily-contracts.reward-money-max", 650.0);
        double xp = plugin.getConfig().getDouble("daily-contracts.reward-global-xp", 120.0);

        List<DailyContract> generated = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            ContractTemplate t = shuffled.get(i);
            int target = ThreadLocalRandom.current().nextInt(t.minTarget(), t.maxTarget() + 1);
            double money = Math.round(ThreadLocalRandom.current().nextDouble(minMoney, maxMoney));
            generated.add(new DailyContract(i, t.job(), t.title(), target, 0, money, xp, false));
        }
        return generated;
    }
}
