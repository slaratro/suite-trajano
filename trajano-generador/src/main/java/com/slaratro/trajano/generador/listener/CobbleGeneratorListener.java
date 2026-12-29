package com.slaratro.trajano.generador.listener;

import com.slaratro.trajano.generador.TrajanoGeneradorPlugin;
import com.slaratro.trajano.generador.service.GeneratorTableService;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;

/**
 * Intercepta generadores tradicionales de Cobblestone (lava + agua) y de Stone
 * (agua cayendo sobre lava corriente) sin afectar jamás la creación de obsidiana.
 */
public final class CobbleGeneratorListener implements Listener {

    private static final BlockFace[] NEIGHBORS = {
        BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
    };

    private final TrajanoGeneradorPlugin plugin;

    public CobbleGeneratorListener(TrajanoGeneradorPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        if (!plugin.isGeneratorEnabled()) return;

        Block source = event.getBlock();
        Material sourceType = source.getType();
        if (sourceType != Material.LAVA && sourceType != Material.WATER) return;

        String worldName = source.getWorld().getName();
        if (plugin.getConfig().getStringList("general.disabled-worlds").contains(worldName)) {
            return;
        }

        Block toBlock = event.getToBlock();
        boolean generatesCobble = false;
        boolean generatesStone = false;

        if (sourceType == Material.LAVA) {
            // Caso 1: Lava fluye hacia un bloque vacío/agua-corriente que toca agua -> Cobblestone
            Material toType = toBlock.getType();
            if (toType == Material.AIR || toType == Material.CAVE_AIR) {
                if (touchesWater(toBlock)) {
                    generatesCobble = true;
                }
            } else if (toType == Material.WATER) {
                // Lava fluyendo hacia abajo sobre agua -> Stone (vanilla), horizontal -> Cobble
                if (event.getFace() == BlockFace.DOWN) {
                    generatesStone = true;
                } else {
                    generatesCobble = true;
                }
            }
        } else {
            // Caso 2: Agua fluye hacia lava CORRIENTE (level > 0) -> Stone o Cobblestone
            // Nunca interceptamos lava fuente (level == 0) para respetar la generación de Obsidiana
            if (toBlock.getType() == Material.LAVA && isFlowingLiquid(toBlock)) {
                if (event.getFace() == BlockFace.DOWN) {
                    generatesStone = true;
                } else {
                    generatesCobble = true;
                }
            } else if ((toBlock.getType() == Material.AIR || toBlock.getType() == Material.CAVE_AIR)
                && touchesFlowingLava(toBlock)) {
                // Agua que al entrar al aire quedaría junto a lava corriente
                return; // Dejar que el flujo de lava lo procese limpiamente sin duplicar
            }
        }

        if (!generatesCobble && !generatesStone) return;

        event.setCancelled(true);
        Material result = plugin.getTableService().roll(worldName, generatesStone);
        toBlock.setType(result, true);

        Location center = toBlock.getLocation().add(0.5, 0.5, 0.5);
        toBlock.getWorld().playSound(center, Sound.BLOCK_LAVA_EXTINGUISH, 0.35f, 2.0f);
        toBlock.getWorld().spawnParticle(Particle.LARGE_SMOKE, center.clone().add(0, 0.4, 0), 3, 0.2, 0.1, 0.2, 0.01);

        if (plugin.getConfig().getBoolean("general.rare-effects", true) && GeneratorTableService.isRareMaterial(result)) {
            boolean isFullBlock = GeneratorTableService.isFullMineralBlock(result);
            toBlock.getWorld().playSound(
                center,
                isFullBlock ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                isFullBlock ? 0.6f : 0.7f,
                isFullBlock ? 1.4f : 1.25f
            );
            toBlock.getWorld().spawnParticle(
                isFullBlock ? Particle.TOTEM_OF_UNDYING : Particle.END_ROD,
                center.clone().add(0, 0.5, 0),
                isFullBlock ? 16 : 6,
                0.3, 0.3, 0.3,
                0.04
            );
        }
    }

    private boolean touchesWater(Block block) {
        for (BlockFace face : NEIGHBORS) {
            if (face == BlockFace.DOWN) continue;
            if (block.getRelative(face).getType() == Material.WATER) {
                return true;
            }
        }
        return false;
    }

    private boolean touchesFlowingLava(Block block) {
        for (BlockFace face : NEIGHBORS) {
            Block rel = block.getRelative(face);
            if (rel.getType() == Material.LAVA && isFlowingLiquid(rel)) {
                return true;
            }
        }
        return false;
    }

    private boolean isFlowingLiquid(Block block) {
        return block.getBlockData() instanceof Levelled levelled && levelled.getLevel() > 0;
    }
}
