package com.slaratro.trajano.items.listener;

import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.items.TrajanoItemsPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Reemplaza :emojis: en el chat, actualiza ítems custom existentes y envía el Resource Pack oficial.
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
        Player player = event.getPlayer();
        upgradeInventoryItems(player);

        if (!plugin.getConfig().getBoolean("resource-pack.enabled", false)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                sendPack(player);
            }
        }, 20L);
    }

    public boolean sendPack(Player player) {
        if (!plugin.getConfig().getBoolean("resource-pack.enabled", false)) return false;
        String baseUrl = plugin.getConfig().getString("resource-pack.url", "");
        if (baseUrl == null || baseUrl.isBlank()) return false;

        String sha1 = plugin.getPackBuilder().getLastSha1();
        if (sha1 == null || sha1.length() != 40) {
            sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        }
        if (sha1 == null || sha1.length() != 40) return false;

        boolean required = plugin.getConfig().getBoolean("resource-pack.required", false);
        Component prompt = TextUtil.parse(plugin.getConfig().getString(
            "resource-pack.prompt",
            "<gold>Descarga el Resource Pack oficial de Trajano para ver texturas custom."
        ));

        // Cache-buster por hash corto para que el cliente siempre descargue cambios nuevos
        String sep = baseUrl.contains("?") ? "&" : "?";
        String versionedUrl = baseUrl + sep + "v=" + sha1.substring(0, 8);
        UUID packId = UUID.nameUUIDFromBytes(("trajano-pack:" + sha1).getBytes(StandardCharsets.UTF_8));

        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo()
                .id(packId)
                .uri(URI.create(versionedUrl))
                .hash(sha1)
                .build();

            ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .prompt(prompt)
                .required(required)
                .replace(true)
                .build();

            player.sendResourcePacks(request);
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("Error enviando Resource Pack a " + player.getName() + ": " + e.getMessage());
            return false;
        }
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        Player player = event.getPlayer();
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> TextUtil.send(player, "<green>¡Resource Pack de Trajano cargado! Usa <yellow>/titems</yellow> para ver tus ítems custom.</green>");
            case DECLINED -> TextUtil.send(player, "<yellow>Rechazaste el Resource Pack. Puedes cargarlo cuando quieras con <white>/titems pack</white>.</yellow>");
            case FAILED_DOWNLOAD -> TextUtil.send(player, "<red>No se pudo descargar el Resource Pack. Intenta de nuevo con <white>/titems pack</white>.</red>");
            default -> {}
        }
    }

    public void upgradeInventoryItems(Player player) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && plugin.getRegistry().upgradeItemAppearance(item)) {
                inv.setItem(i, item);
            }
        }
    }
}
