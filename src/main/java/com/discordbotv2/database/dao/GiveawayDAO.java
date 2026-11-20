package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.Giveaway;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class GiveawayDAO {

    private final DataSource ds;

    public GiveawayDAO(DataSource ds) {
        this.ds = ds;
    }

    public long create(String guildId, String channelId, String hostId, String prize,
                       int winners, long endAt, String requirementsJson) throws SQLException {
        try (Connection c = ds.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO giveaways(guild_id, channel_id, host_id, prize, winners, end_at, " +
                            "requirements_json, ended) VALUES(?,?,?,?,?,?,?,0)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, guildId);
                ps.setString(2, channelId);
                ps.setString(3, hostId);
                ps.setString(4, prize);
                ps.setInt(5, winners);
                ps.setLong(6, endAt);
                ps.setString(7, requirementsJson);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) return keys.getLong(1);
                }
            }
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
                if (rs.next()) return rs.getLong(1);
            }
        }
        return -1;
    }

    public void setMessageId(long giveawayId, String messageId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE giveaways SET message_id=? WHERE id=?")) {
            ps.setString(1, messageId);
            ps.setLong(2, giveawayId);
            ps.executeUpdate();
        }
    }

    public Optional<Giveaway> findById(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM giveaways WHERE id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public List<Giveaway> listExpired() throws SQLException {
        List<Giveaway> out = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM giveaways WHERE ended=0 AND end_at <= ?")) {
            ps.setLong(1, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public void end(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE giveaways SET ended=1 WHERE id=?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public void addEntry(long giveawayId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT OR IGNORE INTO giveaway_entries(giveaway_id, user_id) VALUES(?,?)")) {
            ps.setLong(1, giveawayId);
            ps.setString(2, userId);
            ps.executeUpdate();
        }
    }

    public void removeEntry(long giveawayId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM giveaway_entries WHERE giveaway_id=? AND user_id=?")) {
            ps.setLong(1, giveawayId);
            ps.setString(2, userId);
            ps.executeUpdate();
        }
    }

    public List<String> getEntries(long giveawayId) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id FROM giveaway_entries WHERE giveaway_id=?")) {
            ps.setLong(1, giveawayId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(rs.getString("user_id"));
            }
        }
        return out;
    }

    private Giveaway map(ResultSet rs) throws SQLException {
        return new Giveaway(
                rs.getLong("id"),
                rs.getString("guild_id"),
                rs.getString("channel_id"),
                rs.getString("message_id"),
                rs.getString("host_id"),
                rs.getString("prize"),
                rs.getInt("winners"),
                rs.getLong("end_at"),
                rs.getString("requirements_json"),
                rs.getInt("ended") == 1
        );
    }
}