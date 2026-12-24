package com.slaratro.trajano.laburos.model;

public final class DailyContract {

    private final int slotIndex;
    private final TipoTrabajo job;
    private final String title;
    private final int target;
    private int progress;
    private final double rewardMoney;
    private final double rewardGlobalXp;
    private boolean completed;

    public DailyContract(int slotIndex, TipoTrabajo job, String title, int target, int progress, double rewardMoney, double rewardGlobalXp, boolean completed) {
        this.slotIndex = slotIndex;
        this.job = job;
        this.title = title;
        this.target = target;
        this.progress = progress;
        this.rewardMoney = rewardMoney;
        this.rewardGlobalXp = rewardGlobalXp;
        this.completed = completed;
    }

    public int getSlotIndex() { return slotIndex; }
    public TipoTrabajo getJob() { return job; }
    public String getTitle() { return title; }
    public int getTarget() { return target; }
    public int getProgress() { return progress; }
    public double getRewardMoney() { return rewardMoney; }
    public double getRewardGlobalXp() { return rewardGlobalXp; }
    public boolean isCompleted() { return completed; }

    public boolean increment(int amount) {
        if (completed) return false;
        progress = Math.min(target, progress + amount);
        if (progress >= target) {
            completed = true;
            return true;
        }
        return false;
    }
}
