package com.slaratro.trajano.laburos.storage;

import com.slaratro.trajano.laburos.TrajanoLaburosPlugin;
import com.slaratro.trajano.laburos.model.AutoSwitchMode;
import com.slaratro.trajano.laburos.model.DailyContract;
import com.slaratro.trajano.laburos.model.PlayerJobProfile;
import com.slaratro.trajano.laburos.model.TipoTrabajo;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistencia SQLite (driver incluido en Paper 1.21) con escrituras asíncronas
 * y migración automática del viejo plugins/MisLaburos/trabajos.yml.
 */
public final class LaburosDatabase {

    private final TrajanoLaburosPlugin plugin;
    private final String jdbcUrl;
    private Connection connection;

    public LaburosDatabase(TrajanoLaburosPlugin plugin) {
        this.plugin = plugin;
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        File dbFile = new File(plugin.getDataFolder(), "trajano_laburos.db");
        this.jdbcUrl = "jdbc:sqlite:" + dbFile.getAbsolutePath();
    }

    public synchronized void init() throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement st = connection.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_profiles (
                    uuid TEXT PRIMARY KEY,
                    active_job TEXT NOT NULL DEFAULT 'DESEMPLEADO',
                    previous_job TEXT NOT NULL DEFAULT 'DESEMPLEADO',
                    auto_mode TEXT NOT NULL DEFAULT 'SUGGEST',
                    global_level INTEGER NOT NULL DEFAULT 1,
                    global_xp REAL NOT NULL DEFAULT 0,
                    prestige INTEGER NOT NULL DEFAULT 0,
                    total_earned REAL NOT NULL DEFAULT 0
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS player_job_progress (
                    uuid TEXT NOT NULL,
                    job TEXT NOT NULL,
                    level INTEGER NOT NULL DEFAULT 1,
                    xp REAL NOT NULL DEFAULT 0,
                    PRIMARY KEY (uuid, job)
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS daily_contracts (
                    uuid TEXT NOT NULL,
                    contract_date TEXT NOT NULL,
                    slot_index INTEGER NOT NULL,
                    job TEXT NOT NULL,
                    title TEXT NOT NULL,
                    target INTEGER NOT NULL,
                    progress INTEGER NOT NULL DEFAULT 0,
                    reward_money REAL NOT NULL,
                    reward_xp REAL NOT NULL,
                    completed INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (uuid, contract_date, slot_index)
                )
            """);
        }
        migrateLegacyYamlIfNeeded();
    }

    private void migrateLegacyYamlIfNeeded() {
        File legacyFile = new File(plugin.getDataFolder().getParentFile(), "MisLaburos/trabajos.yml");
        if (!legacyFile.exists()) return;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(legacyFile);
        int migrated = 0;
        for (String key : yaml.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                TipoTrabajo job = TipoTrabajo.valueOf(yaml.getString(key, "DESEMPLEADO"));
                try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT OR IGNORE INTO player_profiles (uuid, active_job) VALUES (?, ?)"
                )) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, job.name());
                    if (ps.executeUpdate() > 0) migrated++;
                }
            } catch (Exception ignored) {}
        }
        if (migrated > 0) {
            plugin.getLogger().info("Migrados " + migrated + " jugadores desde el antiguo MisLaburos/trabajos.yml.");
        }
    }

    public synchronized PlayerJobProfile loadProfile(UUID uuid) {
        PlayerJobProfile profile = new PlayerJobProfile(uuid);
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT active_job, previous_job, auto_mode, global_level, global_xp, prestige, total_earned FROM player_profiles WHERE uuid = ?"
        )) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    profile.setPreviousJob(parseJob(rs.getString("previous_job")));
                    profile.setActiveJob(parseJob(rs.getString("active_job")));
                    profile.setPreviousJob(parseJob(rs.getString("previous_job")));
                    profile.setAutoSwitchMode(parseMode(rs.getString("auto_mode")));
                    profile.setGlobalLevel(rs.getInt("global_level"));
                    profile.setGlobalXp(rs.getDouble("global_xp"));
                    profile.setPrestige(rs.getInt("prestige"));
                    profile.setTotalEarned(rs.getDouble("total_earned"));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando perfil " + uuid + ": " + e.getMessage());
        }

        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT job, level, xp FROM player_job_progress WHERE uuid = ?"
        )) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TipoTrabajo job = parseJob(rs.getString("job"));
                    if (job != TipoTrabajo.DESEMPLEADO) {
                        profile.setJobLevel(job, rs.getInt("level"));
                        profile.setJobXp(job, rs.getDouble("xp"));
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando niveles " + uuid + ": " + e.getMessage());
        }
        return profile;
    }

    public void saveProfileAsync(PlayerJobProfile profile) {
        if (!plugin.isEnabled()) {
            saveProfileSync(profile);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> saveProfileSync(profile));
    }

    public synchronized void saveProfileSync(PlayerJobProfile profile) {
        if (connection == null) return;
        try {
            try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO player_profiles (uuid, active_job, previous_job, auto_mode, global_level, global_xp, prestige, total_earned)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    active_job=excluded.active_job,
                    previous_job=excluded.previous_job,
                    auto_mode=excluded.auto_mode,
                    global_level=excluded.global_level,
                    global_xp=excluded.global_xp,
                    prestige=excluded.prestige,
                    total_earned=excluded.total_earned
            """)) {
                ps.setString(1, profile.getUuid().toString());
                ps.setString(2, profile.getActiveJob().name());
                ps.setString(3, profile.getPreviousJob().name());
                ps.setString(4, profile.getAutoSwitchMode().name());
                ps.setInt(5, profile.getGlobalLevel());
                ps.setDouble(6, profile.getGlobalXp());
                ps.setInt(7, profile.getPrestige());
                ps.setDouble(8, profile.getTotalEarned());
                ps.executeUpdate();
            }

            try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO player_job_progress (uuid, job, level, xp)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid, job) DO UPDATE SET
                    level=excluded.level,
                    xp=excluded.xp
            """)) {
                for (TipoTrabajo job : TipoTrabajo.values()) {
                    if (job == TipoTrabajo.DESEMPLEADO) continue;
                    ps.setString(1, profile.getUuid().toString());
                    ps.setString(2, job.name());
                    ps.setInt(3, profile.getJobLevel(job));
                    ps.setDouble(4, profile.getJobXp(job));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando perfil " + profile.getUuid() + ": " + e.getMessage());
        }
    }

    public synchronized List<DailyContract> loadContracts(UUID uuid, LocalDate date) {
        List<DailyContract> list = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT slot_index, job, title, target, progress, reward_money, reward_xp, completed FROM daily_contracts WHERE uuid = ? AND contract_date = ? ORDER BY slot_index ASC"
        )) {
            ps.setString(1, uuid.toString());
            ps.setString(2, date.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new DailyContract(
                        rs.getInt("slot_index"),
                        parseJob(rs.getString("job")),
                        rs.getString("title"),
                        rs.getInt("target"),
                        rs.getInt("progress"),
                        rs.getDouble("reward_money"),
                        rs.getDouble("reward_xp"),
                        rs.getInt("completed") == 1
                    ));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error cargando contratos " + uuid + ": " + e.getMessage());
        }
        return list;
    }

    public void saveContractsAsync(UUID uuid, LocalDate date, List<DailyContract> contracts) {
        List<DailyContract> snapshot = new ArrayList<>(contracts);
        if (!plugin.isEnabled()) {
            saveContractsSync(uuid, date, snapshot);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> saveContractsSync(uuid, date, snapshot));
    }

    public synchronized void saveContractsSync(UUID uuid, LocalDate date, List<DailyContract> contracts) {
        if (connection == null) return;
        try (PreparedStatement ps = connection.prepareStatement("""
            INSERT INTO daily_contracts (uuid, contract_date, slot_index, job, title, target, progress, reward_money, reward_xp, completed)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid, contract_date, slot_index) DO UPDATE SET
                progress=excluded.progress,
                completed=excluded.completed
        """)) {
            for (DailyContract c : contracts) {
                ps.setString(1, uuid.toString());
                ps.setString(2, date.toString());
                ps.setInt(3, c.getSlotIndex());
                ps.setString(4, c.getJob().name());
                ps.setString(5, c.getTitle());
                ps.setInt(6, c.getTarget());
                ps.setInt(7, c.getProgress());
                ps.setDouble(8, c.getRewardMoney());
                ps.setDouble(9, c.getRewardGlobalXp());
                ps.setInt(10, c.isCompleted() ? 1 : 0);
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            plugin.getLogger().warning("Error guardando contratos " + uuid + ": " + e.getMessage());
        }
    }

    public synchronized Map<UUID, Integer> getTopGlobalLevels(int limit) {
        Map<UUID, Integer> top = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(
            "SELECT uuid, (prestige * 1000 + global_level) AS score, global_level FROM player_profiles ORDER BY score DESC, global_xp DESC LIMIT ?"
        )) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    top.put(UUID.fromString(rs.getString("uuid")), rs.getInt("global_level"));
                }
            }
        } catch (SQLException ignored) {}
        return top;
    }

    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {}
            connection = null;
        }
    }

    private TipoTrabajo parseJob(String name) {
        try {
            return TipoTrabajo.valueOf(name);
        } catch (Exception e) {
            return TipoTrabajo.DESEMPLEADO;
        }
    }

    private AutoSwitchMode parseMode(String name) {
        try {
            return AutoSwitchMode.valueOf(name);
        } catch (Exception e) {
            return AutoSwitchMode.SUGGEST;
        }
    }
}
