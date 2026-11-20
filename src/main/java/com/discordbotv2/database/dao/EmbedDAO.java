package com.discordbotv2.database.dao;

import com.discordbotv2.database.model.EmbedData;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EmbedDAO {

    private final DataSource ds;

    public EmbedDAO(DataSource ds) {
        this.ds = ds;
    }

    public long create(EmbedData e) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (Connection c = ds.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO embeds(guild_id, name, title, description, color, footer, thumbnail, " +
                            "image, author_name, author_icon, timestamp, fields_json, buttons_json, " +
                            "created_by, created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                bindEmbed(ps, e);
                ps.setLong(15, now);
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

    public void update(EmbedData e) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE embeds SET title=?, description=?, color=?, footer=?, thumbnail=?, " +
                             "image=?, author_name=?, author_icon=?, timestamp=?, fields_json=?, " +
                             "buttons_json=? WHERE id=?")) {
            ps.setString(1, e.title());
            ps.setString(2, e.description());
            ps.setString(3, e.color());
            ps.setString(4, e.footer());
            ps.setString(5, e.thumbnail());
            ps.setString(6, e.image());
            ps.setString(7, e.authorName());
            ps.setString(8, e.authorIcon());
            ps.setInt(9, e.timestamp() ? 1 : 0);
            ps.setString(10, e.fieldsJson());
            ps.setString(11, e.buttonsJson());
            ps.setLong(12, e.id());
            ps.executeUpdate();
        }
    }

    public Optional<EmbedData> findById(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM embeds WHERE id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public Optional<EmbedData> findByName(String guildId, String name) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM embeds WHERE guild_id=? AND name=?")) {
            ps.setString(1, guildId);
            ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    public List<EmbedData> listByGuild(String guildId) throws SQLException {
        List<EmbedData> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM embeds WHERE guild_id=? ORDER BY name ASC")) {
            ps.setString(1, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public boolean delete(String guildId, String name) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM embeds WHERE guild_id=? AND name=?")) {
            ps.setString(1, guildId);
            ps.setString(2, name);
            return ps.executeUpdate() > 0;
        }
    }

    private void bindEmbed(PreparedStatement ps, EmbedData e) throws SQLException {
        ps.setString(1, e.guildId());
        ps.setString(2, e.name());
        ps.setString(3, e.title());
        ps.setString(4, e.description());
        ps.setString(5, e.color());
        ps.setString(6, e.footer());
        ps.setString(7, e.thumbnail());
        ps.setString(8, e.image());
        ps.setString(9, e.authorName());
        ps.setString(10, e.authorIcon());
        ps.setInt(11, e.timestamp() ? 1 : 0);
        ps.setString(12, e.fieldsJson());
        ps.setString(13, e.buttonsJson());
        ps.setString(14, e.createdBy());
    }

    private EmbedData map(ResultSet rs) throws SQLException {
        String buttons = null;
        try {
            buttons = rs.getString("buttons_json");
        } catch (SQLException ignored) {
            // Colonna non ancora esistente (migrazione in corso)
        }
        return new EmbedData(
                rs.getLong("id"),
                rs.getString("guild_id"),
                rs.getString("name"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("color"),
                rs.getString("footer"),
                rs.getString("thumbnail"),
                rs.getString("image"),
                rs.getString("author_name"),
                rs.getString("author_icon"),
                rs.getInt("timestamp") == 1,
                rs.getString("fields_json"),
                buttons,
                rs.getString("created_by"),
                rs.getLong("created_at")
        );
    }
}