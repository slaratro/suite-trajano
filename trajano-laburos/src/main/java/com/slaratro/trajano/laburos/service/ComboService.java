package com.slaratro.trajano.laburos.service;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sistema de Racha / Combo en tiempo real con BossBar interactiva.
 * Premia la actividad continua sin AFK con multiplicadores x1.10 -> x1.25 -> x1.50.
 */
public final class ComboService {

    private static final class ComboState {
        int actions;
        long lastActivityMs;
        BossBar bossBar;
    }

    private final TrajanoLaburosPlugin plugin;
    private final Map<UUID, ComboState> states = new ConcurrentHashMap<>();
    private BukkitTask decayTask;

    public ComboService(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        decayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickDecay, 20L, 20L);
    }

    public void shutdown() {
        if (decayTask != null) {
            decayTask.cancel();
            decayTask = null;
        }
        for (Map.Entry<UUID, ComboState> entry : states.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && entry.getValue().bossBar != null) {
                p.hideBossBar(entry.getValue().bossBar);
            }
        }
        states.clear();
    }

    public double recordAction(Player player) {
        if (!plugin.getConfig().getBoolean("combo.enabled", true)) {
            return 1.0;
        }

        ComboState state = states.computeIfAbsent(player.getUniqueId(), k -> new ComboState());
        state.actions++;
        state.lastActivityMs = System.currentTimeMillis();

        double mult = computeMultiplier(state.actions);
        updateBossBar(player, state, mult);
        return mult;
    }

    public double getMultiplier(UUID uuid) {
        ComboState state = states.get(uuid);
        if (state == null) return 1.0;
        return computeMultiplier(state.actions);
    }

    public int getActions(UUID uuid) {
        ComboState state = states.get(uuid);
        return state == null ? 0 : state.actions;
    }

    public void clear(Player player) {
        ComboState state = states.remove(player.getUniqueId());
        if (state != null && state.bossBar != null) {
            player.hideBossBar(state.bossBar);
        }
    }

    private double computeMultiplier(int actions) {
        int t3 = plugin.getConfig().getInt("combo.tiers.tier3-actions", 40);
        int t2 = plugin.getConfig().getInt("combo.tiers.tier2-actions", 20);
        int t1 = plugin.getConfig().getInt("combo.tiers.tier1-actions", 8);

        if (actions >= t3) return plugin.getConfig().getDouble("combo.tiers.tier3-mult", 1.50);
        if (actions >= t2) return plugin.getConfig().getDouble("combo.tiers.tier2-mult", 1.25);
        if (actions >= t1) return plugin.getConfig().getDouble("combo.tiers.tier1-mult", 1.10);
        return 1.0;
    }

    private void updateBossBar(Player player, ComboState state, double mult) {
        int t1 = plugin.getConfig().getInt("combo.tiers.tier1-actions", 8);
        if (state.actions < t1) return; // Mostrar BossBar recién al activar la racha

        BossBar.Color color = mult >= 1.5 ? BossBar.Color.RED : (mult >= 1.25 ? BossBar.Color.YELLOW : BossBar.Color.GREEN);
        String label = String.format(
            "<gold><bold>⚡ RACHA ACTIVA</bold></gold> <yellow>x%.2f</yellow> <dark_gray>|</dark_gray> <gray>%d acciones</gray>",
            mult, state.actions
        );

        if (state.bossBar == null) {
            state.bossBar = BossBar.bossBar(TextUtil.parse(label), 1.0f, color, BossBar.Overlay.NOTCHED_10);
            player.showBossBar(state.bossBar);
        } else {
            state.bossBar.name(TextUtil.parse(label));
            state.bossBar.color(color);
            state.bossBar.progress(1.0f);
        }
    }

    private void tickDecay() {
        long timeoutMs = plugin.getConfig().getInt("combo.timeout-seconds", 15) * 1000L;
        long now = System.currentTimeMillis();

        Iterator<Map.Entry<UUID, ComboState>> it = states.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ComboState> entry = it.next();
            ComboState state = entry.getValue();
            long elapsed = now - state.lastActivityMs;
            Player player = Bukkit.getPlayer(entry.getKey());

            if (player == null || !player.isOnline() || elapsed >= timeoutMs) {
                if (player != null && state.bossBar != null) {
                    player.hideBossBar(state.bossBar);
                }
                it.remove();
            } else if (state.bossBar != null) {
                float remaining = Math.max(0.0f, Math.min(1.0f, 1.0f - (float) elapsed / timeoutMs));
                state.bossBar.progress(remaining);
            }
        }
    }
}
