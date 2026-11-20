// ===== FILE: src/main/java/com/discordbotv2/database/dao/LevelDAO.java =====
package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.LevelData;
import com.discordbotv2.database.model.TopEntry;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class LevelDAO {

    private final DataSource ds;

    public LevelDAO(DataSource ds) {
        this.ds = ds;
    }

    public LevelData getOrCreate(String guildId, String userId) throws SQLException {
        Optional<LevelData> existing = find(guildId, userId);
        if (existing.isPresent()) return existing.get();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO levels(guild_id, user_id, xp, level, last_msg_at) VALUES(?,?,0,0,0)")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.executeUpdate();
        }
        return find(guildId, userId).orElseThrow();
    }

    public Optional<LevelData> find(String guildId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM levels WHERE guild_id=? AND user_id=?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public void addXp(String guildId, String userId, long amount) throws SQLException {
        getOrCreate(guildId, userId);
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE levels SET xp = xp + ?, last_msg_at=? WHERE guild_id=? AND user_id=?")) {
            ps.setLong(1, amount);
            ps.setLong(2, now);
            ps.setString(3, guildId);
            ps.setString(4, userId);
            ps.executeUpdate();
        }
    }

    public void setXp(String guildId, String userId, long xp, int level) throws SQLException {
        getOrCreate(guildId, userId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE levels SET xp=?, level=? WHERE guild_id=? AND user_id=?")) {
            ps.setLong(1, xp);
            ps.setInt(2, level);
            ps.setString(3, guildId);
            ps.setString(4, userId);
            ps.executeUpdate();
        }
    }

    public List<TopEntry> top(String guildId, int limit) throws SQLException {
        List<TopEntry> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id, xp FROM levels WHERE guild_id=? ORDER BY xp DESC LIMIT ?")) {
            ps.setString(1, guildId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new TopEntry(rs.getString("user_id"), rs.getLong("xp")));
            }
        }
        return out;
    }

    public long rank(String guildId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT COUNT(*) + 1 FROM levels WHERE guild_id=? AND xp > " +
                             "(SELECT COALESCE(xp,0) FROM levels WHERE guild_id=? AND user_id=?)")) {
            ps.setString(1, guildId);
            ps.setString(2, guildId);
            ps.setString(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong(1);
            }
        }
        return 0;
    }

    private LevelData map(ResultSet rs) throws SQLException {
        return new LevelData(
                rs.getString("guild_id"),
                rs.getString("user_id"),
                rs.getLong("xp"),
                rs.getInt("level"),
                rs.getLong("last_msg_at")
        );
    }
}