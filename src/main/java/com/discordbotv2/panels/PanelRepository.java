package com.discordbotv2.panels;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PanelRepository {

    private final DataSource dataSource;

    public PanelRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public RolePanel savePanel(String guildId, String channelId, String type,
                               String title, String description,
                               List<PanelOption> options) throws SQLException {
        RolePanel existing = findByGuildAndType(guildId, type);
        String panelId = existing != null ? existing.id() : UUID.randomUUID().toString();
        long now = System.currentTimeMillis() / 1000L;

        try (Connection conn = dataSource.getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                if (existing == null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO role_panels " +
                            "(id,guild_id,channel_id,message_id,panel_type,title,description,created_at,updated_at) " +
                            "VALUES (?,?,?,?,?,?,?,?,?)")) {
                        ps.setString(1, panelId);
                        ps.setString(2, guildId);
                        ps.setString(3, channelId);
                        ps.setNull(4, java.sql.Types.VARCHAR);
                        ps.setString(5, type);
                        ps.setString(6, title);
                        ps.setString(7, description);
                        ps.setLong(8, now);
                        ps.setLong(9, now);
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE role_panels SET channel_id=?, title=?, description=?, updated_at=? " +
                            "WHERE id=?")) {
                        ps.setString(1, channelId);
                        ps.setString(2, title);
                        ps.setString(3, description);
                        ps.setLong(4, now);
                        ps.setString(5, panelId);
                        ps.executeUpdate();
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM role_panel_options WHERE panel_id=?")) {
                    ps.setString(1, panelId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO role_panel_options " +
                        "(panel_id,role_id,label,emoji,display_order) VALUES (?,?,?,?,?)")) {
                    for (PanelOption option : options) {
                        ps.setString(1, panelId);
                        ps.setString(2, option.roleId());
                        ps.setString(3, option.label());
                        ps.setString(4, option.emoji());
                        ps.setInt(5, option.displayOrder());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(oldAutoCommit);
            }
        }

        return findById(panelId);
    }

    public void updateMessage(String panelId, String channelId, String messageId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE role_panels SET channel_id=?, message_id=?, updated_at=? WHERE id=?")) {
            ps.setString(1, channelId);
            ps.setString(2, messageId);
            ps.setLong(3, System.currentTimeMillis() / 1000L);
            ps.setString(4, panelId);
            ps.executeUpdate();
        }
    }

    public RolePanel findById(String panelId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id,guild_id,channel_id,message_id,panel_type,title,description,created_at,updated_at " +
                     "FROM role_panels WHERE id=?")) {
            ps.setString(1, panelId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return readPanel(rs, conn);
            }
        }
    }

    public RolePanel findByGuildAndType(String guildId, String type) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id,guild_id,channel_id,message_id,panel_type,title,description,created_at,updated_at " +
                     "FROM role_panels WHERE guild_id=? AND panel_type=?")) {
            ps.setString(1, guildId);
            ps.setString(2, type);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return readPanel(rs, conn);
            }
        }
    }

    private RolePanel readPanel(ResultSet rs, Connection conn) throws SQLException {
        String panelId = rs.getString("id");
        List<PanelOption> options = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT role_id,label,emoji,display_order FROM role_panel_options " +
                "WHERE panel_id=? ORDER BY display_order")) {
            ps.setString(1, panelId);
            try (ResultSet optionsRs = ps.executeQuery()) {
                while (optionsRs.next()) {
                    options.add(new PanelOption(
                            optionsRs.getString("role_id"),
                            optionsRs.getString("label"),
                            optionsRs.getString("emoji"),
                            optionsRs.getInt("display_order")
                    ));
                }
            }
        }
        return new RolePanel(
                panelId,
                rs.getString("guild_id"),
                rs.getString("channel_id"),
                rs.getString("message_id"),
                rs.getString("panel_type"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getLong("created_at"),
                rs.getLong("updated_at"),
                options
        );
    }
}
