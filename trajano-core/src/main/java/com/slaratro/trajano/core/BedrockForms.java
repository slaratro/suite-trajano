package com.slaratro.trajano.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Puente seguro (sin dependencia dura en compile-time) hacia Floodgate/Cumulus
 * para abrir formularios nativos de Bedrock a jugadores de celular/consola.
 */
public final class BedrockForms {

    private BedrockForms() {}

    public static boolean isBedrockPlayer(UUID uuid) {
        if (Bukkit.getPluginManager().getPlugin("floodgate") == null) {
            return false;
        }
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            return (boolean) apiClass.getMethod("isFloodgatePlayer", UUID.class).invoke(api, uuid);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Intenta abrir un SimpleForm de Cumulus para un jugador Bedrock.
     * Devuelve true si el formulario se envió correctamente; false para usar fallback a GUI chest.
     */
    public static boolean sendSimpleForm(
        Player player,
        String title,
        String content,
        List<String> buttonLabels,
        IntConsumer onButtonClick
    ) {
        if (!isBedrockPlayer(player.getUniqueId())) {
            return false;
        }
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);

            Class<?> simpleFormClass = Class.forName("org.geysermc.cumulus.form.SimpleForm");
            Object builder = simpleFormClass.getMethod("builder").invoke(null);
            Class<?> builderClass = builder.getClass();

            builderClass.getMethod("title", String.class).invoke(builder, title);
            builderClass.getMethod("content", String.class).invoke(builder, content);

            Method buttonMethod = builderClass.getMethod("button", String.class);
            for (String label : buttonLabels) {
                buttonMethod.invoke(builder, label);
            }

            // Handler con Consumer<SimpleFormResponse>
            Class<?> consumerClass = java.util.function.Consumer.class;
            java.util.function.Consumer<Object> handler = response -> {
                try {
                    int idx = (int) response.getClass().getMethod("clickedButtonId").invoke(response);
                    onButtonClick.accept(idx);
                } catch (Throwable ignored) {}
            };
            builderClass.getMethod("validResultHandler", consumerClass).invoke(builder, handler);

            Object form = builderClass.getMethod("build").invoke(builder);

            // FloodgateApi#sendForm(UUID, Form)
            Class<?> formInterface = Class.forName("org.geysermc.cumulus.form.Form");
            apiClass.getMethod("sendForm", UUID.class, formInterface).invoke(api, player.getUniqueId(), form);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
