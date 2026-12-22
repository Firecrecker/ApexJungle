// ===== FILE: src/main/java/com/apexjungle/database/dao/GuildDAO.java =====
package com.apexjungle.database.dao;

import com.apexjungle.database.model.GuildConfig;
import com.apexjungle.database.model.WelcomeFeature;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;

public class GuildDAO {

    private final DataSource ds;

    public GuildDAO(DataSource ds) {
        this.ds = ds;
    }

    public GuildConfig getOrCreate(String guildId) throws SQLException {
        Optional<GuildConfig> opt = find(guildId);
        if (opt.isPresent()) return opt.get();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO guilds(id) VALUES(?)")) {
            ps.setString(1, guildId);
            ps.executeUpdate();
        }
        return find(guildId).orElseThrow(() -> new SQLException("Guild non creata"));
    }

    public Optional<GuildConfig> find(String guildId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM guilds WHERE id=?")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public void setPrefix(String guildId, String prefix) throws SQLException { update("prefix", guildId, prefix); }
    public void setLocale(String guildId, String locale) throws SQLException { update("locale", guildId, locale); }
    public void setWelcomeChannel(String g, String v) throws SQLException { update("welcome_channel", g, v); }
    public void setWelcomeMsg(String g, String v) throws SQLException { update("welcome_msg", g, v); }
    public void setGoodbyeChannel(String g, String v) throws SQLException { update("goodbye_channel", g, v); }
    public void setGoodbyeMsg(String g, String v) throws SQLException { update("goodbye_msg", g, v); }
    public void setAutoroleId(String g, String v) throws SQLException { update("autorole_id", g, v); }
    public void setModlogChannel(String g, String v) throws SQLException { update("modlog_channel", g, v); }
    public void setTicketCategory(String g, String v) throws SQLException { update("ticket_category", g, v); }
    public void setTicketLogChannel(String g, String v) throws SQLException { update("ticket_log_channel", g, v); }
    public void setAiChannel(String g, String v) throws SQLException { update("ai_channel", g, v); }
    public void setStarboardChannel(String g, String v) throws SQLException { update("starboard_channel", g, v); }
    public void setMuteRole(String g, String v) throws SQLException { update("mute_role", g, v); }
    public void setLevelChannel(String g, String v) throws SQLException { update("level_channel", g, v); }
    public void setSuggestionsChannel(String g, String v) throws SQLException { update("suggestions_channel", g, v); }
    public void setStarboardThreshold(String g, int v) throws SQLException { update("starboard_threshold", g, v); }

    public void setFeatureEnabled(String g, WelcomeFeature feature, boolean enabled) throws SQLException {
        update(feature.enabledColumn, g, enabled ? 1 : 0);
    }

    /** Imposta il canale o il ruolo della funzione e la attiva, con un'unica scrittura. */
    public void enableFeature(String guildId, WelcomeFeature feature, String targetId) throws SQLException {
        getOrCreate(guildId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE guilds SET " + feature.targetColumn + "=?, "
                     + feature.enabledColumn + "=1 WHERE id=?")) {
            ps.setString(1, targetId);
            ps.setString(2, guildId);
            ps.executeUpdate();
        }
    }

    public void disableWelcomeFeatures(String guildId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE guilds SET welcome_enabled=0, "
                     + "goodbye_enabled=0, autorole_enabled=0 WHERE id=?")) {
            ps.setString(1, guildId);
            ps.executeUpdate();
        }
    }

    private void update(String column, String guildId, Object value) throws SQLException {
        getOrCreate(guildId);
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE guilds SET " + column + "=? WHERE id=?")) {
            if (value == null) ps.setNull(1, Types.VARCHAR);
            else if (value instanceof Integer i) ps.setInt(1, i);
            else ps.setString(1, value.toString());
            ps.setString(2, guildId);
            ps.executeUpdate();
        }
    }

    private GuildConfig map(ResultSet rs) throws SQLException {
        return new GuildConfig(
                rs.getString("id"),
                rs.getString("prefix"),
                rs.getString("locale"),
                rs.getString("welcome_channel"),
                rs.getString("welcome_msg"),
                rs.getString("goodbye_channel"),
                rs.getString("goodbye_msg"),
                rs.getString("autorole_id"),
                rs.getString("modlog_channel"),
                rs.getString("ticket_category"),
                rs.getString("ticket_log_channel"),
                rs.getString("ai_channel"),
                rs.getString("starboard_channel"),
                rs.getInt("starboard_threshold"),
                rs.getString("mute_role"),
                rs.getString("level_channel"),
                rs.getString("suggestions_channel"),
                rs.getInt("welcome_enabled") == 1,
                rs.getInt("goodbye_enabled") == 1,
                rs.getInt("autorole_enabled") == 1
        );
    }
}