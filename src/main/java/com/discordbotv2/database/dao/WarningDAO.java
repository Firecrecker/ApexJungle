// ===== FILE: src/main/java/com/discordbotv2/database/dao/WarningDAO.java =====
package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.Warning;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class WarningDAO {

    private final DataSource ds;

    public WarningDAO(DataSource ds) {
        this.ds = ds;
    }

    public long add(String guildId, String userId, String moderatorId, String reason) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO warnings(guild_id, user_id, moderator_id, reason, created_at, active) " +
                             "VALUES(?,?,?,?,?,1)")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setString(3, moderatorId);
            ps.setString(4, reason);
            ps.setLong(5, now);
            ps.executeUpdate();
        }
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT last_insert_rowid()")) {
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong(1);
            }
        }
        return -1;
    }

    public boolean remove(String guildId, String userId, long warnId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE warnings SET active=0 WHERE guild_id=? AND user_id=? AND id=? AND active=1")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setLong(3, warnId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<Warning> listActive(String guildId, String userId) throws SQLException {
        List<Warning> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM warnings WHERE guild_id=? AND user_id=? AND active=1 ORDER BY created_at DESC")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public int countActive(String guildId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT COUNT(*) FROM warnings WHERE guild_id=? AND user_id=? AND active=1")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        return 0;
    }

    private Warning map(ResultSet rs) throws SQLException {
        return new Warning(
                rs.getLong("id"),
                rs.getString("guild_id"),
                rs.getString("user_id"),
                rs.getString("moderator_id"),
                rs.getString("reason"),
                rs.getLong("created_at"),
                rs.getInt("active") == 1
        );
    }
}