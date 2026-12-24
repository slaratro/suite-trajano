package com.slaratro.trajano.laburos.model;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerJobProfile {

    private final UUID uuid;
    private TipoTrabajo activeJob = TipoTrabajo.DESEMPLEADO;
    private TipoTrabajo previousJob = TipoTrabajo.DESEMPLEADO;
    private AutoSwitchMode autoSwitchMode = AutoSwitchMode.SUGGEST;

    private int globalLevel = 1;
    private double globalXp = 0.0;
    private int prestige = 0;
    private double totalEarned = 0.0;

    private final Map<TipoTrabajo, Integer> jobLevels = new EnumMap<>(TipoTrabajo.class);
    private final Map<TipoTrabajo, Double> jobXp = new EnumMap<>(TipoTrabajo.class);

    public PlayerJobProfile(UUID uuid) {
        this.uuid = uuid;
        for (TipoTrabajo t : TipoTrabajo.values()) {
            if (t != TipoTrabajo.DESEMPLEADO) {
                jobLevels.put(t, 1);
                jobXp.put(t, 0.0);
            }
        }
    }

    public UUID getUuid() { return uuid; }

    public TipoTrabajo getActiveJob() { return activeJob; }
    public void setActiveJob(TipoTrabajo job) {
        if (this.activeJob != TipoTrabajo.DESEMPLEADO && this.activeJob != job) {
            this.previousJob = this.activeJob;
        }
        this.activeJob = job;
    }

    public TipoTrabajo getPreviousJob() { return previousJob; }
    public void setPreviousJob(TipoTrabajo previousJob) { this.previousJob = previousJob; }

    public AutoSwitchMode getAutoSwitchMode() { return autoSwitchMode; }
    public void setAutoSwitchMode(AutoSwitchMode autoSwitchMode) { this.autoSwitchMode = autoSwitchMode; }

    public int getGlobalLevel() { return globalLevel; }
    public void setGlobalLevel(int globalLevel) { this.globalLevel = Math.max(1, globalLevel); }

    public double getGlobalXp() { return globalXp; }
    public void setGlobalXp(double globalXp) { this.globalXp = Math.max(0.0, globalXp); }

    public int getPrestige() { return prestige; }
    public void setPrestige(int prestige) { this.prestige = Math.max(0, prestige); }

    public double getTotalEarned() { return totalEarned; }
    public void setTotalEarned(double totalEarned) { this.totalEarned = Math.max(0.0, totalEarned); }
    public void addEarned(double amount) { this.totalEarned += Math.max(0.0, amount); }

    public int getJobLevel(TipoTrabajo job) {
        return jobLevels.getOrDefault(job, 1);
    }

    public void setJobLevel(TipoTrabajo job, int level) {
        if (job != TipoTrabajo.DESEMPLEADO) {
            jobLevels.put(job, Math.max(1, level));
        }
    }

    public double getJobXp(TipoTrabajo job) {
        return jobXp.getOrDefault(job, 0.0);
    }

    public void setJobXp(TipoTrabajo job, double xp) {
        if (job != TipoTrabajo.DESEMPLEADO) {
            jobXp.put(job, Math.max(0.0, xp));
        }
    }

    public static double requiredJobXp(int level) {
        return Math.round(120.0 * Math.pow(level, 1.35));
    }

    public static double requiredGlobalXp(int level) {
        return Math.round(200.0 * Math.pow(level, 1.45));
    }
}
