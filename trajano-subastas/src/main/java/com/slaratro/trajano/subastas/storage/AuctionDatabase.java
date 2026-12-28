package com.slaratro.trajano.subastas.storage;

import com.slaratro.trajano.subastas.TrajanoSubastasPlugin;
import com.slaratro.trajano.subastas.model.AuctionListing;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Almacena subastas activas, expiradas y notificaciones de venta offline en SQLite.
 * Usa ItemStack#serializeAsBytes() de Paper 1.21 para conservar 100% PDC y encantamientos custom.
 */
public final class AuctionDatabase {

    private final TrajanoSubastasPlugin plugin;
    private final String jdbcUrl;
    private Connection connection;

    public AuctionDatabase(TrajanoSubastasPlugin plugin) {
        this.plugin = plugin;
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        File db = new File(plugin.getDataFolder(), "trajano_subastas.db");
        this.jdbcUrl = "jdbc:sqlite:" + db.getAbsolutePath();
    }

    public synchronized void init() throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement st = connection.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS auctions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    seller_uuid TEXT NOT NULL,
                    seller_name TEXT NOT NULL,
                    item_bytes BLOB NOT NULL,
                    price REAL NOT NULL,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    expired_bin INTEGER NOT NULL DEFAULT 0
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS offline_notifications (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    player_uuid TEXT NOT NULL,
                    message TEXT NOT NULL
                )
            """);
        }
    }

    public synchronized long insertListing(UUID sellerUuid, String sellerName, ItemStack item, double price, long createdAt, long expiresAt) {
        try (PreparedStatement ps = connection.prepareStatement(
            "INSERT INTO auctions (seller_uuid, seller_name, item_bytes, price, created_at, expires_at, expired_bin) VALUES (?, ?, ?, ?, ?, ?, 0)",
            Statement.RETURN_GENERATED_KEYS
        )) {
            ps.setString(1, sellerUuid.toString());
            ps.setString(2, sellerName);
            ps.setBytes(3, item.serializeAsBytes());
            ps.setDouble(4, price);
            ps.setLong(5, createdAt);
            ps.setLong(6, expiresAt);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error insertando subasta: " + e.getMessage());
        }
        return -1L;
    }

    public synchronized List<AuctionListing> loadAll() {
        List<AuctionListing> list = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM auctions ORDER BY created_at DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    ItemStack item = ItemStack.deserializeBytes(rs.getBytes("item_bytes"));
                    list.add(new AuctionListing(
                        rs.getLong("id"),
                        UUID.fromString(rs.getString("seller_uuid")),
                        rs.getString("seller_name"),
                        item,
                        rs.getDouble("price"),
                        rs.getLong("created_at"),
                        rs.getLong("expires_at"),
                        rs.getInt("expired_bin") == 1
                    ));
                } catch (Exception ex) {
                    plugin.getLogger().warning("No se pudo deserializar subasta #" + rs.getLong("id") + ": " + ex.getMessage());
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error cargando subastas: " + e.getMessage());
        }
        return list;
    }

    public synchronized boolean deleteListing(long id) {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM auctions WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            return false;
        }
    }

    public synchronized void markExpired(long id) {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE auctions SET expired_bin = 1 WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException ignored) {}
    }

    public synchronized void addNotification(UUID uuid, String miniMessage) {
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO offline_notifications (player_uuid, message) VALUES (?, ?)")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, miniMessage);
            ps.executeUpdate();
        } catch (SQLException ignored) {}
    }

    public synchronized List<String> consumeNotifications(UUID uuid) {
        List<String> msgs = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement("SELECT message FROM offline_notifications WHERE player_uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) msgs.add(rs.getString("message"));
            }
        } catch (SQLException ignored) {}
        if (!msgs.isEmpty()) {
            try (PreparedStatement del = connection.prepareStatement("DELETE FROM offline_notifications WHERE player_uuid = ?")) {
                del.setString(1, uuid.toString());
                del.executeUpdate();
            } catch (SQLException ignored) {}
        }
        return msgs;
    }

    public synchronized void close() {
        if (connection != null) {
            try { connection.close(); } catch (SQLException ignored) {}
            connection = null;
        }
    }
}
