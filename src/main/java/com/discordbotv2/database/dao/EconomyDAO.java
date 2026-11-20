// ===== FILE: src/main/java/com/discordbotv2/database/dao/EconomyDAO.java =====
package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.EconomyData;
import com.discordbotv2.database.model.TopEntry;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EconomyDAO {

    private final DataSource ds;

    public EconomyDAO(DataSource ds) {
        this.ds = ds;
    }

    public EconomyData getOrCreate(String guildId, String userId) throws SQLException {
        Optional<EconomyData> existing = find(guildId, userId);
        if (existing.isPresent()) return existing.get();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO economy(guild_id, user_id, balance, bank, last_daily, last_work, inventory_json) " +
                             "VALUES(?,?,0,0,0,0,'[]')")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.executeUpdate();
        }
        return find(guildId, userId).orElseThrow();
    }

    public Optional<EconomyData> find(String guildId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM economy WHERE guild_id=? AND user_id=?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public void addBalance(String guildId, String userId, long amount) throws SQLException {
        getOrCreate(guildId, userId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE economy SET balance = balance + ? WHERE guild_id=? AND user_id=?")) {
            ps.setLong(1, amount);
            ps.setString(2, guildId);
            ps.setString(3, userId);
            ps.executeUpdate();
        }
    }

    public boolean removeBalance(String guildId, String userId, long amount) throws SQLException {
        getOrCreate(guildId, userId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE economy SET balance = balance - ? WHERE guild_id=? AND user_id=? AND balance >= ?")) {
            ps.setLong(1, amount);
            ps.setString(2, guildId);
            ps.setString(3, userId);
            ps.setLong(4, amount);
            return ps.executeUpdate() > 0;
        }
    }

    public void setLastDaily(String guildId, String userId, long timestamp) throws SQLException {
        updateLong("last_daily", guildId, userId, timestamp);
    }

    public void setLastWork(String guildId, String userId, long timestamp) throws SQLException {
        updateLong("last_work", guildId, userId, timestamp);
    }

    public List<TopEntry> top(String guildId, int limit) throws SQLException {
        List<TopEntry> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id, balance FROM economy WHERE guild_id=? ORDER BY balance DESC LIMIT ?")) {
            ps.setString(1, guildId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new TopEntry(rs.getString("user_id"), rs.getLong("balance")));
            }
        }
        return out;
    }

    private void updateLong(String column, String guildId, String userId, long value) throws SQLException {
        getOrCreate(guildId, userId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE economy SET " + column + "=? WHERE guild_id=? AND user_id=?")) {
            ps.setLong(1, value);
            ps.setString(2, guildId);
            ps.setString(3, userId);
            ps.executeUpdate();
        }
    }

    private EconomyData map(ResultSet rs) throws SQLException {
        return new EconomyData(
                rs.getString("guild_id"),
                rs.getString("user_id"),
                rs.getLong("balance"),
                rs.getLong("bank"),
                rs.getLong("last_daily"),
                rs.getLong("last_work"),
                rs.getString("inventory_json")
        );
    }
}