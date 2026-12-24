package com.slaratro.trajano.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Utilidades de formato moderno Adventure / MiniMessage para toda la Suite Trajano.
 */
public final class TextUtil {

    public static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<gradient:#fbbf24:#f97316><bold>TRAJANO</bold></gradient> <dark_gray>»</dark_gray> ";

    private TextUtil() {}

    public static Component parse(String miniMessage) {
        return MM.deserialize(miniMessage).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component prefixed(String miniMessage) {
        return MM.deserialize(PREFIX + miniMessage);
    }

    public static void send(Player player, String miniMessage) {
        player.sendMessage(prefixed(miniMessage));
    }

    public static void sendActionBar(Player player, String miniMessage) {
        player.sendActionBar(MM.deserialize(miniMessage));
    }

    public static void sendTitle(Player player, String title, String subtitle) {
        Title t = Title.title(
            MM.deserialize(title),
            MM.deserialize(subtitle),
            Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(1800), Duration.ofMillis(450))
        );
        player.showTitle(t);
    }

    public static void playOk(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
    }

    public static void playClick(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
    }

    public static void playError(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
    }

    public static void playLevelUp(Player player) {
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.15f);
    }

    public static String formatMoney(double amount) {
        if (amount >= 1_000_000) return String.format("%.2fM", amount / 1_000_000.0);
        if (amount >= 10_000) return String.format("%.1fk", amount / 1_000.0);
        if (amount == Math.floor(amount)) return String.format("%.0f", amount);
        return String.format("%.2f", amount);
    }

    public static String progressBar(double current, double max, int bars) {
        double ratio = max <= 0 ? 1.0 : Math.max(0.0, Math.min(1.0, current / max));
        int filled = (int) Math.round(ratio * bars);
        StringBuilder sb = new StringBuilder("<green>");
        for (int i = 0; i < bars; i++) {
            if (i == filled) sb.append("</green><dark_gray>");
            sb.append("▪");
        }
        sb.append("</dark_gray>");
        return sb.toString();
    }

    public static String toRoman(int number) {
        return switch (number) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(number);
        };
    }
}
