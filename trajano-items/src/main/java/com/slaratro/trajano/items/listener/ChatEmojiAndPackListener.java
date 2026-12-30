package com.slaratro.trajano.items.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reemplaza :emojis: en el chat y envía el Resource Pack oficial si está configurado en config.yml.
 */
public final class ChatEmojiAndPackListener implements Listener {

    private final TrajanoItemsPlugin plugin;
    private final Map<String, Component> emojis = new LinkedHashMap<>();

    public ChatEmojiAndPackListener(TrajanoItemsPlugin plugin) {
        this.plugin = plugin;
        reloadEmojis();
    }

    public void reloadEmojis() {
        emojis.clear();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("chat-emojis.map");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            String replacement = sec.getString(key);
            if (replacement != null) {
                emojis.put(key, TextUtil.MM.deserialize(replacement));
            }
        }
    }

    public Map<String, Component> getEmojis() {
        return emojis;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.getConfig().getBoolean("chat-emojis.enabled", true)) return;
        if (!event.getPlayer().hasPermission("trajano.items.use")) return;

        Component msg = event.message();
        for (Map.Entry<String, Component> entry : emojis.entrySet()) {
            msg = msg.replaceText(TextReplacementConfig.builder()
                .matchLiteral(entry.getKey())
                .replacement(entry.getValue())
                .build());
        }
        event.message(msg);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("resource-pack.enabled", false)) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        if (url == null || url.isBlank()) return;

        boolean required = plugin.getConfig().getBoolean("resource-pack.required", false);
        Component prompt = TextUtil.parse(plugin.getConfig().getString("resource-pack.prompt", "Resource Pack Trajano"));

        if (sha1 != null && sha1.length() == 40) {
            event.getPlayer().setResourcePack(url, hexToBytes(sha1), prompt, required);
        } else {
            event.getPlayer().setResourcePack(url, null, prompt, required);
        }
    }

    private byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
