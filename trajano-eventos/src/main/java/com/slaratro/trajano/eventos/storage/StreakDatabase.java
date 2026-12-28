package com.slaratro.trajano.eventos.storage;

import com.slaratro.trajano.eventos.TrajanoEventosPlugin;
import org.bukkit.Bukkit;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;

public final class StreakDatabase {

    public record StreakRecord(int currentDay, LocalDate lastClaimDate, int totalClaims) {}

    private final TrajanoEventosPlugin plugin;
    private final String jdbcUrl;
    private Connection connection;

    public StreakDatabase(TrajanoEventosPlugin plugin) {
        this.plugin = plugin;
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        File db = new File(plugin.getDataFolder(), "trajano_eventos.db");
        this.jdbcUrl = "jdbc:sqlite:" + db.getAbsolutePath();
    }

    public synchronized void init() throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement st = connection.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS daily_streaks (
                    uuid TEXT PRIMARY KEY,
                    current_day INTEGER NOT NULL DEFAULT 0,
                    last_claim_date TEXT,
                    total_claims INTEGER NOT NULL DEFAULT 0
                )
            """);
        }
    }

    public synchronized StreakRecord load(UUID uuid) {
        if (connection == null) return new StreakRecord(0, null, 0);
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT current_day, last_claim_date, total_claims FROM daily_streaks WHERE uuid = ?"
        )) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String dateStr = rs.getString("last_claim_date");
                    LocalDate date = (dateStr != null && !dateStr.isEmpty()) ? LocalDate.parse(dateStr) : null;
                    return new StreakRecord(rs.getInt("current_day"), date, rs.getInt("total_claims"));
                }
            }
        } catch (Exception ignored) {}
        return new StreakRecord(0, null, 0);
    }

    public void saveAsync(UUID uuid, StreakRecord record) {
        if (!plugin.isEnabled()) {
            saveSync(uuid, record);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> saveSync(uuid, record));
    }

    public synchronized void saveSync(UUID uuid, StreakRecord record) {
        if (connection == null) return;
        try (PreparedStatement ps = connection.prepareStatement("""
            INSERT INTO daily_streaks (uuid, current_day, last_claim_date, total_claims)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                current_day=excluded.current_day,
                last_claim_date=excluded.last_claim_date,
                total_claims=excluded.total_claims
        """)) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, record.currentDay());
            ps.setString(3, record.lastClaimDate() != null ? record.lastClaimDate().toString() : "");
            ps.setInt(4, record.totalClaims());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando racha diaria: " + e.getMessage());
        }
    }

    public synchronized void close() {
        if (connection != null) {
            try { connection.close(); } catch (SQLException ignored) {}
            connection = null;
        }
    }
}
