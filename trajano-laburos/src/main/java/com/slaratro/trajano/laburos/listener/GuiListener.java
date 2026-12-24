package com.slaratro.trajano.laburos.listener;

import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.gui.LaburosMenuHolder;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class GuiListener implements Listener {

    private final TrajanoLaburosPlugin plugin;

    public GuiListener(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof LaburosMenuHolder)) {
            return;
        }
        event.setCancelled(true);

        // Solo procesar clicks en el inventario superior (GUI)
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        String action = clicked.getItemMeta()
            .getPersistentDataContainer()
            .get(plugin.getMenu().getActionKey(), PersistentDataType.STRING);
        if (action == null || action.equals("noop")) return;

        if (action.startsWith("job:")) {
            TipoTrabajo job = TipoTrabajo.valueOf(action.substring(4));
            plugin.getJobManager().setJob(player, job, false);
            plugin.getMenu().openMain(player); // Refresca el brillo en vivo sin cerrar bruscamente
        } else if (action.equals("toggle_auto")) {
            plugin.getJobManager().cycleAutoSwitch(player);
            plugin.getMenu().openMain(player);
        } else if (action.equals("swap_prev")) {
            if (plugin.getJobManager().swapPreviousJob(player)) {
                plugin.getMenu().openMain(player);
            }
        } else if (action.equals("open_contracts")) {
            plugin.getMenu().openContracts(player);
        } else if (action.equals("open_main")) {
            plugin.getMenu().openMain(player);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof LaburosMenuHolder) {
            event.setCancelled(true);
        }
    }
}
