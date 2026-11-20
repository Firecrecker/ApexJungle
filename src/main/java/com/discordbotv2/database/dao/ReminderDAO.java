// ===== FILE: src/main/java/com/discordbotv2/database/dao/ReminderDAO.java =====
package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.Reminder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class ReminderDAO {

    private final DataSource ds;

    public ReminderDAO(DataSource ds) {
        this.ds = ds;
    }

    public long create(String userId, String guildId, String channelId, String message, long remindAt) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO reminders(user_id, guild_id, channel_id, message, remind_at, done) " +
                             "VALUES(?,?,?,?,?,0)")) {
            ps.setString(1, userId);
            ps.setString(2, guildId);
            ps.setString(3, channelId);
            ps.setString(4, message);
            ps.setLong(5, remindAt);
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

    public List<Reminder> listPending() throws SQLException {
        List<Reminder> out = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM reminders WHERE done=0 AND remind_at <= ?")) {
            ps.setLong(1, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public void markDone(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE reminders SET done=1 WHERE id=?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public List<Reminder> listByUser(String userId) throws SQLException {
        List<Reminder> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM reminders WHERE user_id=? AND done=0 ORDER BY remind_at ASC")) {
            ps.setString(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    private Reminder map(ResultSet rs) throws SQLException {
        return new Reminder(
                rs.getLong("id"),
                rs.getString("user_id"),
                rs.getString("guild_id"),
                rs.getString("channel_id"),
                rs.getString("message"),
                rs.getLong("remind_at"),
                rs.getInt("done") == 1
        );
    }
}