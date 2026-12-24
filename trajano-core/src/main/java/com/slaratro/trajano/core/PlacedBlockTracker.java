package com.slaratro.trajano.core;

import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Rastrea bloques colocados por jugadores usando el PersistentDataContainer del Chunk.
 * Sobrevive reinicios del servidor y previene exploits de poner y romper bloques.
 */
public final class PlacedBlockTracker {

    private static final int MAX_ENTRIES_PER_CHUNK = 2048;
    private final NamespacedKey key;

    public PlacedBlockTracker(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "player_placed_blocks");
    }

    private int pack(Block block) {
        int lx = block.getX() & 15;
        int lz = block.getZ() & 15;
        int ly = (block.getY() + 64) & 0xFFF;
        return (lx << 16) | (lz << 12) | ly;
    }

    public void markPlaced(Block block) {
        Chunk chunk = block.getChunk();
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        int packed = pack(block);
        int[] existing = pdc.get(key, PersistentDataType.INTEGER_ARRAY);

        if (existing == null || existing.length == 0) {
            pdc.set(key, PersistentDataType.INTEGER_ARRAY, new int[]{packed});
            return;
        }

        for (int v : existing) {
            if (v == packed) return;
        }

        int[] updated;
        if (existing.length >= MAX_ENTRIES_PER_CHUNK) {
            updated = new int[MAX_ENTRIES_PER_CHUNK];
            System.arraycopy(existing, 1, updated, 0, MAX_ENTRIES_PER_CHUNK - 1);
            updated[MAX_ENTRIES_PER_CHUNK - 1] = packed;
        } else {
            updated = new int[existing.length + 1];
            System.arraycopy(existing, 0, updated, 0, existing.length);
            updated[existing.length] = packed;
        }
        pdc.set(key, PersistentDataType.INTEGER_ARRAY, updated);
    }

    /**
     * Comprueba si el bloque fue colocado por un jugador y lo elimina del registro al romperse.
     */
    public boolean consumeIfPlaced(Block block) {
        Chunk chunk = block.getChunk();
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        int[] existing = pdc.get(key, PersistentDataType.INTEGER_ARRAY);
        if (existing == null || existing.length == 0) {
            return false;
        }

        int packed = pack(block);
        int foundIdx = -1;
        for (int i = 0; i < existing.length; i++) {
            if (existing[i] == packed) {
                foundIdx = i;
                break;
            }
        }
        if (foundIdx == -1) {
            return false;
        }

        if (existing.length == 1) {
            pdc.remove(key);
        } else {
            int[] updated = new int[existing.length - 1];
            System.arraycopy(existing, 0, updated, 0, foundIdx);
            System.arraycopy(existing, foundIdx + 1, updated, foundIdx, existing.length - foundIdx - 1);
            pdc.set(key, PersistentDataType.INTEGER_ARRAY, updated);
        }
        return true;
    }

    public boolean isPlaced(Block block) {
        Chunk chunk = block.getChunk();
        int[] existing = chunk.getPersistentDataContainer().get(key, PersistentDataType.INTEGER_ARRAY);
        if (existing == null) return false;
        int packed = pack(block);
        for (int v : existing) {
            if (v == packed) return true;
        }
        return false;
    }
}
