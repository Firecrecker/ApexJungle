// ===== FILE: src/main/java/com/apexjungle/database/dao/TicketDAO.java =====
package com.apexjungle.database.dao;

import com.apexjungle.database.model.Ticket;
import com.apexjungle.database.model.TicketMessage;
import com.apexjungle.database.model.TicketCategory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class TicketDAO {

    private final DataSource ds;

    public TicketDAO(DataSource ds) {
        this.ds = ds;
    }

    public long create(String guildId, String channelId, String userId, String category) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO tickets(guild_id, channel_id, user_id, category, status, created_at) " +
                             "VALUES(?,?,?,?, 'open', ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, guildId);
            ps.setString(2, channelId);
            ps.setString(3, userId);
            ps.setString(4, category);
            ps.setLong(5, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        return -1;
    }

    public long nextTicketNumber(String guildId) throws SQLException {
        String sql = "INSERT INTO ticket_counters(guild_id, last_number) " +
                "VALUES(?, COALESCE((SELECT COUNT(*) + 1 FROM tickets WHERE guild_id=?), 1)) " +
                "ON CONFLICT(guild_id) DO UPDATE " +
                "SET last_number=ticket_counters.last_number + 1 " +
                "RETURNING last_number";
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, guildId);
            ps.setString(2, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong("last_number");
            }
        }
        throw new SQLException("Impossibile assegnare il numero progressivo del ticket per la guild " + guildId);
    }

    public Optional<Ticket> findByChannel(String channelId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM tickets WHERE channel_id=?")) {
            ps.setString(1, channelId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public Optional<Ticket> findOpenByUser(String guildId, String userId, String category) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM tickets WHERE guild_id=? AND user_id=? AND category=? " +
                             "AND status='open' ORDER BY id DESC LIMIT 1")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setString(3, category);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public void closeTicket(String channelId, String closedBy) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET status='closed', closed_at=? WHERE channel_id=?")) {
            ps.setLong(1, now);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void claim(String channelId, String staffId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET claimed_by=? WHERE channel_id=?")) {
            ps.setString(1, staffId);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void release(String channelId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET claimed_by=NULL WHERE channel_id=?")) {
            ps.setString(1, channelId);
            ps.executeUpdate();
        }
    }

    public void setPriority(String channelId, String priority) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET priority=? WHERE channel_id=?")) {
            ps.setString(1, priority);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void setTopic(String channelId, String topic) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET topic=? WHERE channel_id=?")) {
            ps.setString(1, topic);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void touch(String channelId) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET last_activity=? WHERE channel_id=?")) {
            ps.setLong(1, now);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void closeWithReason(String channelId, String closedBy, String reason) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET status='closed', closed_at=?, closed_reason=? WHERE channel_id=?")) {
            ps.setLong(1, now);
            ps.setString(2, reason);
            ps.setString(3, channelId);
            ps.executeUpdate();
        }
    }

    public List<Ticket> findOpenTickets(String guildId) throws SQLException {
        List<Ticket> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM tickets WHERE guild_id=? AND status='open'")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public void setTag(String guildId, String name, String content) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO ticket_tags(guild_id,name,content,created_at) VALUES(?,?,?,?) " +
                             "ON CONFLICT(guild_id,name) DO UPDATE SET content=excluded.content")) {
            ps.setString(1, guildId);
            ps.setString(2, name.toLowerCase(Locale.ROOT));
            ps.setString(3, content);
            ps.setLong(4, now);
            ps.executeUpdate();
        }
    }

    public Optional<String> getTag(String guildId, String name) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT content FROM ticket_tags WHERE guild_id=? AND name=?")) {
            ps.setString(1, guildId);
            ps.setString(2, name.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(rs.getString("content"));
            }
        }
        return Optional.empty();
    }

    public void saveCategory(TicketCategory category) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO ticket_categories(guild_id,key,label,emoji,discord_category_id,transcript_channel_id,active,display_order) " +
                             "VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(guild_id,key) DO UPDATE SET " +
                             "label=excluded.label, emoji=excluded.emoji, discord_category_id=excluded.discord_category_id, " +
                             "transcript_channel_id=excluded.transcript_channel_id, active=excluded.active, display_order=excluded.display_order")) {
            ps.setString(1, category.guildId());
            ps.setString(2, category.key());
            ps.setString(3, category.label());
            ps.setString(4, category.emoji());
            ps.setString(5, category.discordCategoryId());
            ps.setString(6, category.transcriptChannelId());
            ps.setInt(7, category.active() ? 1 : 0);
            ps.setInt(8, category.displayOrder());
            ps.executeUpdate();
        }
    }

    public Optional<TicketCategory> findCategory(String guildId, String key) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM ticket_categories WHERE guild_id=? AND key=?")) {
            ps.setString(1, guildId);
            ps.setString(2, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new TicketCategory(
                            rs.getString("guild_id"), rs.getString("key"),
                            rs.getString("label"), rs.getString("emoji"),
                            rs.getString("discord_category_id"),
                            rs.getString("transcript_channel_id"),
                            rs.getInt("active") == 1,
                            rs.getInt("display_order")));
                }
            }
        }
        return Optional.empty();
    }

    public List<TicketCategory> listCategories(String guildId) throws SQLException {
        List<TicketCategory> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM ticket_categories WHERE guild_id=? AND active=1 ORDER BY display_order")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TicketCategory(
                            rs.getString("guild_id"), rs.getString("key"),
                            rs.getString("label"), rs.getString("emoji"),
                            rs.getString("discord_category_id"),
                            rs.getString("transcript_channel_id"),
                            rs.getInt("active") == 1,
                            rs.getInt("display_order")));
                }
            }
        }
        return out;
    }

    public void saveSetting(String guildId, String key, String value) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO ticket_settings(guild_id,key,value) VALUES(?,?,?) " +
                             "ON CONFLICT(guild_id,key) DO UPDATE SET value=excluded.value")) {
            ps.setString(1, guildId);
            ps.setString(2, key);
            ps.setString(3, value);
            ps.executeUpdate();
        }
    }

    public Optional<String> getSetting(String guildId, String key) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT value FROM ticket_settings WHERE guild_id=? AND key=?")) {
            ps.setString(1, guildId);
            ps.setString(2, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(rs.getString("value"));
            }
        }
        return Optional.empty();
    }

    public void move(String channelId, String category) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tickets SET category=? WHERE channel_id=?")) {
            ps.setString(1, category);
            ps.setString(2, channelId);
            ps.executeUpdate();
        }
    }

    public void addMessage(long ticketId, String userId, String content) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO ticket_messages(ticket_id, user_id, content, sent_at) VALUES(?,?,?,?)")) {
            ps.setLong(1, ticketId);
            ps.setString(2, userId);
            ps.setString(3, content);
            ps.setLong(4, now);
            ps.executeUpdate();
        }
    }

    public List<TicketMessage> getMessages(long ticketId) throws SQLException {
        List<TicketMessage> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM ticket_messages WHERE ticket_id=? ORDER BY sent_at ASC")) {
            ps.setLong(1, ticketId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TicketMessage(
                            rs.getLong("id"),
                            rs.getLong("ticket_id"),
                            rs.getString("user_id"),
                            rs.getString("content"),
                            rs.getLong("sent_at")
                    ));
                }
            }
        }
        return out;
    }

    public int countOpen(String guildId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT COUNT(*) FROM tickets WHERE guild_id=? AND status='open'")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        return 0;
    }

    private Ticket map(ResultSet rs) throws SQLException {
        long closedAt = rs.getLong("closed_at");
        Long closed = rs.wasNull() ? null : closedAt;
        return new Ticket(
                rs.getLong("id"),
                rs.getString("guild_id"),
                rs.getString("channel_id"),
                rs.getString("user_id"),
                rs.getString("category"),
                rs.getString("claimed_by"),
                rs.getString("status"),
                rs.getLong("created_at"),
                closed
        );
    }
}