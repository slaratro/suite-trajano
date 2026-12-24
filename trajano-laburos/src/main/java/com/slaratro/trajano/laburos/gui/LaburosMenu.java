package com.slaratro.trajano.laburos.gui;

import com.slaratro.trajano.core.BedrockForms;
import com.slaratro.trajano.core.ItemBuilder;
import com.slaratro.trajano.core.TextUtil;
import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.DailyContract;
import com.slaratro.trajano.laburos.model.PlayerJobProfile;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class LaburosMenu {

    public static final String ACTION_KEY_NAME = "laburo_action";

    private final TrajanoLaburosPlugin plugin;
    private final NamespacedKey actionKey;

    private static final TipoTrabajo[] DISPLAY_JOBS = {
        TipoTrabajo.MINERO, TipoTrabajo.LENADOR, TipoTrabajo.EXCAVADOR, TipoTrabajo.CONSTRUCTOR, TipoTrabajo.PESCADOR,
        TipoTrabajo.CAZADOR, TipoTrabajo.ENCANTADOR, TipoTrabajo.CRAFTEADOR, TipoTrabajo.HERRERO, TipoTrabajo.ASESINO
    };
    private static final int[] JOB_SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};

    public LaburosMenu(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
        this.actionKey = new NamespacedKey(plugin, ACTION_KEY_NAME);
    }

    public NamespacedKey getActionKey() {
        return actionKey;
    }

    public void openMain(Player player) {
        PlayerJobProfile profile = plugin.getJobManager().getProfile(player.getUniqueId());

        // Intento de formulario nativo para jugadores de Bedrock (Geyser/Floodgate)
        if (BedrockForms.isBedrockPlayer(player.getUniqueId())) {
            List<String> buttons = new ArrayList<>();
            for (TipoTrabajo job : DISPLAY_JOBS) {
                String active = profile.getActiveJob() == job ? " ★ ACTIVO" : "";
                buttons.add(job.getNombre() + " (Nv." + profile.getJobLevel(job) + ")" + active);
            }
            buttons.add("⚡ Modo Cambio Rápido: " + profile.getAutoSwitchMode().getLabel());
            buttons.add("⇄ Volver al Trabajo Anterior (" + profile.getPreviousJob().getNombre() + ")");
            buttons.add("✖ Renunciar al Trabajo");

            String content = "Trabajo actual: " + profile.getActiveJob().getNombre()
                + "\nNivel Global: " + profile.getGlobalLevel()
                + " | Prestigio: " + profile.getPrestige()
                + "\nContratos hoy: " + plugin.getContractService().countCompleted(player.getUniqueId()) + "/3";

            boolean sent = BedrockForms.sendSimpleForm(player, "Oficina de Empleo - Trajano", content, buttons, idx ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (idx >= 0 && idx < DISPLAY_JOBS.length) {
                        plugin.getJobManager().setJob(player, DISPLAY_JOBS[idx], false);
                    } else if (idx == DISPLAY_JOBS.length) {
                        plugin.getJobManager().cycleAutoSwitch(player);
                    } else if (idx == DISPLAY_JOBS.length + 1) {
                        plugin.getJobManager().swapPreviousJob(player);
                    } else if (idx == DISPLAY_JOBS.length + 2) {
                        plugin.getJobManager().setJob(player, TipoTrabajo.DESEMPLEADO, false);
                    }
                })
            );
            if (sent) return;
        }

        // GUI moderna Java de 45 slots (5 filas)
        LaburosMenuHolder holder = new LaburosMenuHolder(LaburosMenuHolder.MenuType.MAIN);
        Inventory inv = Bukkit.createInventory(holder, 45, TextUtil.parse("<gradient:#fbbf24:#f97316><bold>Oficina de Empleo</bold></gradient>"));
        holder.setInventory(inv);

        ItemStack border = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack inner = ItemBuilder.filler(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 45; i++) {
            inv.setItem(i, (i < 9 || i >= 36 || i % 9 == 0 || i % 9 == 8) ? border : inner);
        }

        // Perfil superior centrado (slot 4)
        double reqGlobal = PlayerJobProfile.requiredGlobalXp(profile.getGlobalLevel());
        inv.setItem(4, new ItemBuilder(Material.NETHER_STAR)
            .name("<gold><bold>Tu Perfil Trajano</bold></gold>")
            .lore(
                "<gray>Trabajo activo:</gray> " + profile.getActiveJob().getStyledName(),
                "<gray>Nivel Global:</gray> <yellow>" + profile.getGlobalLevel() + "</yellow> " + TextUtil.progressBar(profile.getGlobalXp(), reqGlobal, 10),
                "<gray>Prestigio:</gray> <light_purple>" + (profile.getPrestige() == 0 ? "Ninguno" : TextUtil.toRoman(profile.getPrestige())) + "</light_purple>",
                "<gray>Total ganado:</gray> <green>$" + TextUtil.formatMoney(profile.getTotalEarned()) + "</green>",
                "",
                "<dark_gray>Tip: Usa <white>/l <oficio></white> para cambiar al instante</dark_gray>"
            )
            .glow(profile.getPrestige() > 0)
            .hideFlags()
            .build());

        // 10 trabajos en 2 filas limpias
        for (int i = 0; i < DISPLAY_JOBS.length; i++) {
            TipoTrabajo job = DISPLAY_JOBS[i];
            boolean isActive = profile.getActiveJob() == job;
            int lvl = profile.getJobLevel(job);
            double xp = profile.getJobXp(job);
            double req = PlayerJobProfile.requiredJobXp(lvl);
            int bonusPct = (int) Math.round((lvl - 1) * plugin.getConfig().getDouble("general.job-level-bonus-per-level", 0.03) * 100);

            inv.setItem(JOB_SLOTS[i], new ItemBuilder(job.getMaterial())
                .name(job.getStyledName() + (isActive ? " <green><bold>✔ ACTIVO</bold></green>" : ""))
                .lore(
                    "<gray>" + job.getDescripcion() + "</gray>",
                    "",
                    "<gray>Nivel:</gray> <yellow>" + lvl + "/50</yellow> <green>(+" + bonusPct + "% pago)</green>",
                    "<gray>Progreso:</gray> " + TextUtil.progressBar(xp, req, 12) + " <dark_gray>(" + (int) xp + "/" + (int) req + ")</dark_gray>",
                    "",
                    isActive ? "<green>★ Este es tu trabajo actual</green>" : "<yellow>▶ Click para activar al instante</yellow>"
                )
                .glow(isActive)
                .hideFlags()
                .pdc(actionKey, "job:" + job.name())
                .build());
        }

        // Barra inferior de acciones rápidas (slots 38, 40, 41, 42)
        inv.setItem(38, new ItemBuilder(Material.CLOCK)
            .name("<gold><bold>⚡ Cambio Rápido:</bold></gold> " + profile.getAutoSwitchMode().getStyled())
            .lore(
                "<gray>" + profile.getAutoSwitchMode().getDescription() + "</gray>",
                "",
                "<yellow>▶ Click para alternar (OFF / SUGERIR / AUTO)</yellow>"
            )
            .glow(profile.getAutoSwitchMode().ordinal() > 0)
            .hideFlags()
            .pdc(actionKey, "toggle_auto")
            .build());

        inv.setItem(39, new ItemBuilder(Material.ENDER_PEARL)
            .name("<aqua><bold>⇄ Alternar al Anterior</bold></aqua>")
            .lore(
                "<gray>Trabajo anterior:</gray> " + profile.getPreviousJob().getStyledName(),
                "",
                "<yellow>▶ Click o usa <white>/l volver</white></yellow>"
            )
            .hideFlags()
            .pdc(actionKey, "swap_prev")
            .build());

        int completed = plugin.getContractService().countCompleted(player.getUniqueId());
        inv.setItem(41, new ItemBuilder(Material.WRITABLE_BOOK)
            .name("<green><bold>📜 Contratos Diarios</bold></green> <gray>(" + completed + "/3)</gray>")
            .lore(
                "<gray>Completa misiones cada día para ganar</gray>",
                "<green>dinero extra</green> <gray>y</gray> <aqua>XP Global</aqua><gray>.</gray>",
                "",
                "<yellow>▶ Click para ver tus contratos</yellow>"
            )
            .glow(completed < 3)
            .hideFlags()
            .pdc(actionKey, "open_contracts")
            .build());

        inv.setItem(42, new ItemBuilder(Material.BARRIER)
            .name("<red><bold>✖ Renunciar al Trabajo</bold></red>")
            .lore(
                "<gray>Quedas desempleado sin perder</gray>",
                "<gray>los niveles acumulados en tus oficios.</gray>"
            )
            .pdc(actionKey, "job:DESEMPLEADO")
            .build());

        player.openInventory(inv);
    }

    public void openContracts(Player player) {
        LaburosMenuHolder holder = new LaburosMenuHolder(LaburosMenuHolder.MenuType.CONTRACTS);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.parse("<gradient:#34d399:#10b981><bold>Contratos Diarios</bold></gradient>"));
        holder.setInventory(inv);

        ItemStack bg = ItemBuilder.filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        List<DailyContract> contracts = plugin.getContractService().getContracts(player.getUniqueId());
        int[] slots = {11, 13, 15};
        for (int i = 0; i < contracts.size() && i < slots.length; i++) {
            DailyContract c = contracts.get(i);
            inv.setItem(slots[i], new ItemBuilder(c.isCompleted() ? Material.LIME_DYE : c.getJob().getMaterial())
                .name((c.isCompleted() ? "<green><bold>✔ COMPLETADO</bold></green> " : "<yellow><bold>Contrato #" + (i + 1) + "</bold></yellow> "))
                .lore(
                    "<gray>Oficio:</gray> " + c.getJob().getStyledName(),
                    "<gray>Objetivo:</gray> <white>" + c.getTitle() + "</white>",
                    "<gray>Avance:</gray> " + TextUtil.progressBar(c.getProgress(), c.getTarget(), 12) + " <white>" + c.getProgress() + "/" + c.getTarget() + "</white>",
                    "",
                    "<gray>Recompensa:</gray> <green>$" + TextUtil.formatMoney(c.getRewardMoney()) + "</green> <gray>+</gray> <aqua>" + (int) c.getRewardGlobalXp() + " XP Global</aqua>",
                    "",
                    c.isCompleted() ? "<green>¡Recompensa entregada!</green>" : "<yellow>▶ Click para activar " + c.getJob().getNombre() + "</yellow>"
                )
                .glow(c.isCompleted())
                .hideFlags()
                .pdc(actionKey, c.isCompleted() ? "noop" : "job:" + c.getJob().name())
                .build());
        }

        inv.setItem(22, new ItemBuilder(Material.ARROW)
            .name("<gray>« Volver a Oficina de Empleo</gray>")
            .pdc(actionKey, "open_main")
            .build());

        player.openInventory(inv);
    }
}
