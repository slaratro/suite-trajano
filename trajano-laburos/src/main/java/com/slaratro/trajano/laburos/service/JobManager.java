package com.slaratro.trajano.laburos.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.AutoSwitchMode;
import com.slaratro.trajano.laburos.model.PlayerJobProfile;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class JobManager {

    private final TrajanoLaburosPlugin plugin;
    private final Map<UUID, PlayerJobProfile> profiles = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastAutoSwitch = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastSuggest = new ConcurrentHashMap<>();

    public JobManager(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    public PlayerJobProfile getProfile(UUID uuid) {
        return profiles.computeIfAbsent(uuid, k -> plugin.getDatabase().loadProfile(k));
    }

    public void unload(UUID uuid) {
        PlayerJobProfile profile = profiles.remove(uuid);
        lastAutoSwitch.remove(uuid);
        lastSuggest.remove(uuid);
        if (profile != null) {
            plugin.getDatabase().saveProfileSync(profile);
        }
    }

    public void saveAll() {
        for (PlayerJobProfile profile : profiles.values()) {
            plugin.getDatabase().saveProfileSync(profile);
        }
    }

    public void setJob(Player player, TipoTrabajo newJob, boolean silent) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        if (profile.getActiveJob() == newJob) {
            if (!silent) {
                TextUtil.send(player, "<gray>Ya tienes activo el trabajo</gray> " + newJob.getStyledName() + "<gray>.</gray>");
            }
            return;
        }

        profile.setActiveJob(newJob);
        plugin.getDatabase().saveProfileAsync(profile);

        if (!silent) {
            TextUtil.playOk(player);
            if (newJob == TipoTrabajo.DESEMPLEADO) {
                TextUtil.send(player, "<red>Renunciaste a tu trabajo activo.</red> <gray>Tu progreso guardado permanece intacto.</gray>");
            } else {
                int lvl = profile.getJobLevel(newJob);
                TextUtil.send(player, "<green>Ahora trabajas como</green> " + newJob.getStyledName() + " <dark_gray>(Nv." + lvl + ")</dark_gray><green>!</green>");
                TextUtil.sendActionBar(player, "<green>✔ Trabajo activo:</green> " + newJob.getStyledName() + " <gray>(Nv." + lvl + ")</gray>");
            }
        }
    }

    public boolean swapPreviousJob(Player player) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        TipoTrabajo prev = profile.getPreviousJob();
        if (prev == TipoTrabajo.DESEMPLEADO || prev == profile.getActiveJob()) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>No tienes un trabajo anterior guardado para alternar.</red>");
            return false;
        }
        setJob(player, prev, false);
        return true;
    }

    public AutoSwitchMode cycleAutoSwitch(Player player) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        AutoSwitchMode next = profile.getAutoSwitchMode().next();
        profile.setAutoSwitchMode(next);
        plugin.getDatabase().saveProfileAsync(profile);
        TextUtil.playClick(player);
        TextUtil.send(player, "<gray>Modo cambio rápido:</gray> " + next.getStyled() + " <dark_gray>—</dark_gray> <gray>" + next.getDescription() + "</gray>");
        return next;
    }

    /**
     * Si el jugador realiza una actividad de otro trabajo, aplica AUTO-SWITCH o SUGERENCIA 1-CLICK.
     * Devuelve true si cambió automáticamente de trabajo para pagar esta misma acción.
     */
    public boolean handleContextualSwitch(Player player, TipoTrabajo suggestedJob) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        if (profile.getActiveJob() == suggestedJob) {
            return true;
        }

        AutoSwitchMode mode = profile.getAutoSwitchMode();
        if (mode == AutoSwitchMode.OFF) {
            return false;
        }

        long now = System.currentTimeMillis();
        if (mode == AutoSwitchMode.AUTO) {
            long cooldownMs = plugin.getConfig().getInt("general.auto-switch-cooldown-seconds", 5) * 1000L;
            long last = lastAutoSwitch.getOrDefault(player.getUniqueId(), 0L);
            if (now - last >= cooldownMs) {
                lastAutoSwitch.put(player.getUniqueId(), now);
                setJob(player, suggestedJob, true);
                TextUtil.playClick(player);
                TextUtil.sendActionBar(
                    player,
                    "<gold>⚡ Cambio rápido →</gold> " + suggestedJob.getStyledName() + " <dark_gray>(Nv." + profile.getJobLevel(suggestedJob) + ")</dark_gray>"
                );
                return true;
            }
            return false;
        }

        // Modo SUGGEST: botón clickeable en chat con cooldown
        long suggestCd = plugin.getConfig().getInt("general.suggest-cooldown-seconds", 12) * 1000L;
        long last = lastSuggest.getOrDefault(player.getUniqueId(), 0L);
        if (now - last >= suggestCd) {
            lastSuggest.put(player.getUniqueId(), now);
            Component button = TextUtil.parse("<green><bold>[Cambiar a " + suggestedJob.getNombre() + "]</bold></green>")
                .clickEvent(ClickEvent.runCommand("/laburo " + suggestedJob.getId()))
                .hoverEvent(HoverEvent.showText(TextUtil.parse("<gray>Haz click para cambiar al instante a</gray> " + suggestedJob.getStyledName())));
            Component msg = TextUtil.prefixed("<gray>Estás realizando tareas de</gray> " + suggestedJob.getStyledName() + "<gray>. </gray>")
                .append(button);
            player.sendMessage(msg);
        }
        return false;
    }

    public void rewardWork(Player player, TipoTrabajo job, double baseMoney, double baseXp) {
        if (baseMoney <= 0) return;

        PlayerJobProfile profile = getProfile(player.getUniqueId());
        int jobLevel = profile.getJobLevel(job);
        double levelMult = 1.0 + ((jobLevel - 1) * plugin.getConfig().getDouble("general.job-level-bonus-per-level", 0.03));
        double prestigeMult = 1.0 + (profile.getPrestige() * plugin.getConfig().getDouble("general.prestige-bonus-per-level", 0.15));
        double comboMult = plugin.getComboService().recordAction(player);

        double finalMoney = Math.round(baseMoney * levelMult * prestigeMult * comboMult * 100.0) / 100.0;
        double finalXp = baseXp * comboMult;

        plugin.getEconomy().depositPlayer(player, finalMoney);
        profile.addEarned(finalMoney);

        addJobXp(player, profile, job, finalXp);
        addGlobalXp(player, finalXp * 0.45);
        plugin.getContractService().recordProgress(player, job, 1);

        String comboSuffix = comboMult > 1.0 ? String.format(" <gold>x%.2f</gold>", comboMult) : "";
        TextUtil.sendActionBar(
            player,
            "<green>+$" + TextUtil.formatMoney(finalMoney) + "</green> <aqua>+" + String.format("%.1f", finalXp) + " XP</aqua> <dark_gray>|</dark_gray> " + job.getStyledName() + " <gray>Nv." + profile.getJobLevel(job) + "</gray>" + comboSuffix
        );
    }

    private void addJobXp(Player player, PlayerJobProfile profile, TipoTrabajo job, double amount) {
        int level = profile.getJobLevel(job);
        double xp = profile.getJobXp(job) + amount;
        boolean leveled = false;

        while (xp >= PlayerJobProfile.requiredJobXp(level) && level < 50) {
            xp -= PlayerJobProfile.requiredJobXp(level);
            level++;
            leveled = true;
        }
        profile.setJobLevel(job, level);
        profile.setJobXp(job, xp);

        if (leveled) {
            double bonus = level * 40.0;
            plugin.getEconomy().depositPlayer(player, bonus);
            TextUtil.playLevelUp(player);
            player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 20, 0.5, 0.5, 0.5);
            TextUtil.sendTitle(
                player,
                "<gradient:#fbbf24:#f59e0b><bold>¡SUBISTE DE NIVEL!</bold></gradient>",
                job.getStyledName() + " <white>Nivel " + level + "</white> <green>(+$" + TextUtil.formatMoney(bonus) + ")</green>"
            );
            plugin.getDatabase().saveProfileAsync(profile);
        }
    }

    public void addGlobalXp(Player player, double amount) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        int level = profile.getGlobalLevel();
        double xp = profile.getGlobalXp() + amount;
        boolean leveled = false;

        while (xp >= PlayerJobProfile.requiredGlobalXp(level) && level < 100) {
            xp -= PlayerJobProfile.requiredGlobalXp(level);
            level++;
            leveled = true;
        }
        profile.setGlobalLevel(level);
        profile.setGlobalXp(xp);

        if (leveled) {
            double reward = level * 60.0;
            plugin.getEconomy().depositPlayer(player, reward);
            TextUtil.playLevelUp(player);
            TextUtil.send(player, "<gold><bold>★ NIVEL GLOBAL " + level + "!</bold></gold> <gray>Recibiste</gray> <green>$" + TextUtil.formatMoney(reward) + "</green><gray>.</gray>");
            if (level % 10 == 0) {
                Bukkit.broadcast(TextUtil.prefixed("<yellow>" + player.getName() + "</yellow> <gray>alcanzó el</gray> <gold><bold>Nivel Global " + level + "</bold></gold><gray>!</gray>"));
            }
            plugin.getDatabase().saveProfileAsync(profile);
        }
    }

    public boolean tryPrestige(Player player) {
        PlayerJobProfile profile = getProfile(player.getUniqueId());
        int req = plugin.getConfig().getInt("general.prestige-required-level", 50);
        if (profile.getGlobalLevel() < req) {
            TextUtil.playError(player);
            TextUtil.send(player, "<red>Necesitas Nivel Global <white>" + req + "</white> para ascender a Prestigio (tienes " + profile.getGlobalLevel() + ").</red>");
            return false;
        }

        profile.setPrestige(profile.getPrestige() + 1);
        profile.setGlobalLevel(1);
        profile.setGlobalXp(0);
        plugin.getDatabase().saveProfileAsync(profile);

        TextUtil.playLevelUp(player);
        Bukkit.broadcast(TextUtil.prefixed(
            "<gradient:#f472b6:#a855f7><bold>✦ PRESTIGIO " + TextUtil.toRoman(profile.getPrestige()) + "</bold></gradient> <yellow>" + player.getName() + "</yellow> <gray>ha ascendido y ganó +15% ganancias permanentes!</gray>"
        ));
        return true;
    }
}
