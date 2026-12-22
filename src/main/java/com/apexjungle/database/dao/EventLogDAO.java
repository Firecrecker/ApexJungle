package com.apexjungle.database.dao;

import com.apexjungle.database.model.EventLogSettings;
import com.apexjungle.database.model.LogEventType;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;

public class EventLogDAO {

    private final DataSource ds;

    public EventLogDAO(DataSource ds) {
        this.ds = ds;
    }

    /** Restituisce le impostazioni del server, completate con i valori predefiniti. */
    public EventLogSettings load(String guildId) throws SQLException {
        String channelId = null;
        boolean includeContent = false;
        Set<LogEventType> enabled = EnumSet.noneOf(LogEventType.class);
        for (LogEventType type : LogEventType.values()) if (type.enabledByDefault) enabled.add(type);

        try (Connection c = ds.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT channel_id, include_content FROM event_log_settings WHERE guild_id=?")) {
                ps.setString(1, guildId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        channelId = rs.getString("channel_id");
                        includeContent = rs.getInt("include_content") == 1;
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT event_type, enabled FROM event_log_types WHERE guild_id=?")) {
                ps.setString(1, guildId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        LogEventType type = LogEventType.valueOf(rs.getString("event_type"));
                        if (rs.getInt("enabled") == 1) enabled.add(type);
                        else enabled.remove(type);
                    }
                }
            }
        }
        return new EventLogSettings(channelId, includeContent, enabled);
    }

    /** @param channelId null per disattivare il logging conservando le altre impostazioni */
    public void setChannel(String guildId, String channelId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO event_log_settings(guild_id, channel_id, updated_at) VALUES(?,?,?) " +
                             "ON CONFLICT(guild_id) DO UPDATE SET channel_id=excluded.channel_id, " +
                             "updated_at=excluded.updated_at")) {
            ps.setString(1, guildId);
            ps.setString(2, channelId);
            ps.setLong(3, now());
            ps.executeUpdate();
        }
    }

    public void setIncludeContent(String guildId, boolean include) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO event_log_settings(guild_id, include_content, updated_at) VALUES(?,?,?) " +
                             "ON CONFLICT(guild_id) DO UPDATE SET include_content=excluded.include_content, " +
                             "updated_at=excluded.updated_at")) {
            ps.setString(1, guildId);
            ps.setInt(2, include ? 1 : 0);
            ps.setLong(3, now());
            ps.executeUpdate();
        }
    }

    public void setTypeEnabled(String guildId, LogEventType type, boolean enabled) throws SQLException {
        try (Connection c = ds.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                // La riga padre deve esistere per rispettare la chiave esterna.
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO event_log_settings(guild_id, updated_at) VALUES(?,?) " +
                                "ON CONFLICT(guild_id) DO UPDATE SET updated_at=excluded.updated_at")) {
                    ps.setString(1, guildId);
                    ps.setLong(2, now());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO event_log_types(guild_id, event_type, enabled) VALUES(?,?,?) " +
                                "ON CONFLICT(guild_id, event_type) DO UPDATE SET enabled=excluded.enabled")) {
                    ps.setString(1, guildId);
                    ps.setString(2, type.name());
                    ps.setInt(3, enabled ? 1 : 0);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(oldAutoCommit);
            }
        }
    }

    private static long now() {
        return System.currentTimeMillis() / 1000L;
    }
}
