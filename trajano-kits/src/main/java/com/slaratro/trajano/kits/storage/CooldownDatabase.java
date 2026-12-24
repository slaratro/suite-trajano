package com.slaratro.trajano.kits.storage;

import com.slaratro.trajano.kits.TrajanoKitsPlugin;
import org.bukkit.Bukkit;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Almacena cooldowns de kits en SQLite para que sobrevivan reinicios del servidor.
 */
public final class CooldownDatabase {

    private final TrajanoKitsPlugin plugin;
    private final String jdbcUrl;
    private Connection connection;

    public CooldownDatabase(TrajanoKitsPlugin plugin) {
        this.plugin = plugin;
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        File db = new File(plugin.getDataFolder(), "trajano_kits.db");
        this.jdbcUrl = "jdbc:sqlite:" + db.getAbsolutePath();
    }

    public synchronized void init() throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement st = connection.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS kit_cooldowns (
                    uuid TEXT NOT NULL,
                    kit_id TEXT NOT NULL,
                    last_claim_ms INTEGER NOT NULL,
                    PRIMARY KEY (uuid, kit_id)
                )
            """);
        }
    }

    public synchronized long getLastClaim(UUID uuid, String kitId) {
        if (connection == null) return 0L;
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT last_claim_ms FROM kit_cooldowns WHERE uuid = ? AND kit_id = ?"
        )) {
            ps.setString(1, uuid.toString());
            ps.setString(2, kitId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("last_claim_ms");
            }
        } catch (SQLException ignored) {}
        return 0L;
    }

    public void recordClaimAsync(UUID uuid, String kitId, long timestampMs) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> recordClaimSync(uuid, kitId, timestampMs));
    }

    public synchronized void recordClaimSync(UUID uuid, String kitId, long timestampMs) {
        if (connection == null) return;
        try (PreparedStatement ps = connection.prepareStatement("""
            INSERT INTO kit_cooldowns (uuid, kit_id, last_claim_ms) VALUES (?, ?, ?)
            ON CONFLICT(uuid, kit_id) DO UPDATE SET last_claim_ms=excluded.last_claim_ms
        """)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, kitId);
            ps.setLong(3, timestampMs);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando cooldown: " + e.getMessage());
        }
    }

    public synchronized void close() {
        if (connection != null) {
            try { connection.close(); } catch (SQLException ignored) {}
            connection = null;
        }
    }
}
