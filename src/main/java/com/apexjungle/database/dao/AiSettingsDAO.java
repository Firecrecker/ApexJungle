package com.apexjungle.database.dao;

import com.apexjungle.database.model.AiSettings;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class AiSettingsDAO {

    public static final int DEFAULT_DAILY_LIMIT = 50;

    private final DataSource ds;

    public AiSettingsDAO(DataSource ds) {
        this.ds = ds;
    }

    public AiSettings load(String guildId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT enabled, channel_id, daily_limit, " +
                     "CASE WHEN usage_day=date('now') THEN usage_count ELSE 0 END AS used " +
                     "FROM ai_settings WHERE guild_id=?")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return new AiSettings(false, null, DEFAULT_DAILY_LIMIT, 0);
                return new AiSettings(rs.getInt("enabled") == 1, rs.getString("channel_id"),
                        rs.getInt("daily_limit"), rs.getInt("used"));
            }
        }
    }

    public void setEnabled(String guildId, boolean enabled) throws SQLException {
        save("enabled", guildId, enabled ? 1 : 0);
    }

    /** @param channelId null per tutti i canali */
    public void setChannel(String guildId, String channelId) throws SQLException {
        save("channel_id", guildId, channelId);
    }

    public void setDailyLimit(String guildId, int limit) throws SQLException {
        save("daily_limit", guildId, limit);
    }

    private void save(String column, String guildId, Object value) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO ai_settings(guild_id, " + column +
                     ") VALUES(?,?) ON CONFLICT(guild_id) DO UPDATE SET " + column + "=excluded." + column)) {
            ps.setString(1, guildId);
            ps.setObject(2, value);
            ps.executeUpdate();
        }
    }

    /** Prenota una risposta con un'unica scrittura. @return false se il limite di oggi è esaurito */
    public boolean reserve(String guildId) throws SQLException {
        return update("UPDATE ai_settings SET " +
                "usage_count = CASE WHEN usage_day=date('now') THEN usage_count+1 ELSE 1 END, " +
                "usage_day = date('now') WHERE guild_id=? AND enabled=1 " +
                "AND (usage_day IS NULL OR usage_day<>date('now') OR usage_count < daily_limit)", guildId);
    }

    /** Restituisce una risposta prenotata ma non data. */
    public void release(String guildId) throws SQLException {
        update("UPDATE ai_settings SET usage_count=usage_count-1 " +
                "WHERE guild_id=? AND usage_day=date('now') AND usage_count>0", guildId);
    }

    private boolean update(String sql, String guildId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, guildId);
            return ps.executeUpdate() == 1;
        }
    }
}
