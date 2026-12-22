package com.apexjungle.database.dao;

import com.apexjungle.database.model.CaseStatus;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.database.model.ModerationCase;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ModerationCaseDAO {

    private static final String SELECT =
            "SELECT c.*, w.active AS warning_active, w.cleared_case_id AS cleared_case_id " +
            "FROM moderation_cases c LEFT JOIN warnings w ON w.case_id = c.id ";

    private final DataSource ds;
    private final WarningDAO warningDAO;

    public ModerationCaseDAO(DataSource ds, WarningDAO warningDAO) {
        this.ds = ds;
        this.warningDAO = warningDAO;
    }

    /** Registra un'azione prima di inviarla a Discord. */
    public ModerationCase open(String guildId, String userId, String moderatorId, ModerationAction action,
                               String reason, Long durationSeconds, String channelId) throws SQLException {
        try (Connection c = ds.getConnection()) {
            long id = insert(c, guildId, userId, moderatorId, action, reason,
                    durationSeconds, channelId, CaseStatus.PENDING);
            return require(c, guildId, id);
        }
    }

    public ModerationCase complete(ModerationCase opened, Integer affectedCount) throws SQLException {
        return close(opened, CaseStatus.COMPLETED, affectedCount);
    }

    public ModerationCase fail(ModerationCase opened) throws SQLException {
        return close(opened, CaseStatus.FAILED, null);
    }

    /** Crea case e warning collegato in un'unica transazione. */
    public ModerationCase warn(String guildId, String userId, String moderatorId, String reason)
            throws SQLException {
        return inTransaction(c -> {
            long caseId = insert(c, guildId, userId, moderatorId, ModerationAction.WARN, reason,
                    null, null, CaseStatus.COMPLETED);
            warningDAO.add(c, guildId, userId, moderatorId, reason, caseId);
            return require(c, guildId, caseId);
        });
    }

    /**
     * Revoca i warning attivi collegandoli a un nuovo case CLEARWARNS, senza cancellare nulla.
     * Se non ci sono warning attivi non viene creato alcun case.
     */
    public Optional<ModerationCase> clearWarnings(String guildId, String userId, String moderatorId)
            throws SQLException {
        return Optional.ofNullable(inTransaction(c -> {
            // La INSERT iniziale acquisisce subito il lock di scrittura di SQLite.
            long caseId = insert(c, guildId, userId, moderatorId, ModerationAction.CLEARWARNS, null,
                    null, null, CaseStatus.COMPLETED);
            int cleared = warningDAO.clearActive(c, guildId, userId, caseId);
            if (cleared == 0) return null;
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE moderation_cases SET affected_count=? WHERE id=?")) {
                ps.setInt(1, cleared);
                ps.setLong(2, caseId);
                ps.executeUpdate();
            }
            return require(c, guildId, caseId);
        }));
    }

    public Optional<ModerationCase> find(String guildId, long id) throws SQLException {
        try (Connection c = ds.getConnection()) {
            return find(c, guildId, id);
        }
    }

    public List<ModerationCase> listByUser(String guildId, String userId, int limit) throws SQLException {
        List<ModerationCase> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT +
                     "WHERE c.guild_id=? AND c.user_id=? ORDER BY c.created_at DESC, c.id DESC LIMIT ?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public int countByUser(String guildId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT COUNT(*) FROM moderation_cases WHERE guild_id=? AND user_id=?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private ModerationCase close(ModerationCase opened, CaseStatus status, Integer affectedCount)
            throws SQLException {
        try (Connection c = ds.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE moderation_cases SET status=?, affected_count=?, updated_at=? " +
                    "WHERE id=? AND status='PENDING'")) {
                ps.setString(1, status.name());
                if (affectedCount == null) ps.setNull(2, Types.INTEGER);
                else ps.setInt(2, affectedCount);
                ps.setLong(3, System.currentTimeMillis() / 1000L);
                ps.setLong(4, opened.id());
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Il case " + opened.id() + " non è in attesa di esito");
                }
            }
            return require(c, opened.guildId(), opened.id());
        }
    }

    private long insert(Connection c, String guildId, String userId, String moderatorId,
                        ModerationAction action, String reason, Long durationSeconds,
                        String channelId, CaseStatus status) throws SQLException {
        long now = System.currentTimeMillis() / 1000L;
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO moderation_cases(guild_id, user_id, moderator_id, action, reason, " +
                "duration_seconds, channel_id, status, created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setString(3, moderatorId);
            ps.setString(4, action.name());
            ps.setString(5, reason);
            if (durationSeconds == null) ps.setNull(6, Types.INTEGER);
            else ps.setLong(6, durationSeconds);
            ps.setString(7, channelId);
            ps.setString(8, status.name());
            ps.setLong(9, now);
            ps.setLong(10, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new SQLException("ID del case non restituito dal database");
    }

    private Optional<ModerationCase> find(Connection c, String guildId, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + "WHERE c.guild_id=? AND c.id=?")) {
            ps.setString(1, guildId);
            ps.setLong(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private ModerationCase require(Connection c, String guildId, long id) throws SQLException {
        return find(c, guildId, id).orElseThrow(() -> new SQLException("Case non trovato: " + id));
    }

    /** Esegue il lavoro in transazione; un risultato null annulla le modifiche. */
    private <T> T inTransaction(TransactionWork<T> work) throws SQLException {
        try (Connection c = ds.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                if (result == null) c.rollback();
                else c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(oldAutoCommit);
            }
        }
    }

    @FunctionalInterface
    private interface TransactionWork<T> {
        T run(Connection c) throws SQLException;
    }

    private ModerationCase map(ResultSet rs) throws SQLException {
        Long duration = getLong(rs, "duration_seconds");
        Long affected = getLong(rs, "affected_count");
        Long warningActive = getLong(rs, "warning_active");
        return new ModerationCase(
                rs.getLong("id"),
                rs.getString("guild_id"),
                rs.getString("user_id"),
                rs.getString("moderator_id"),
                ModerationAction.valueOf(rs.getString("action")),
                rs.getString("reason"),
                duration,
                rs.getString("channel_id"),
                affected == null ? null : affected.intValue(),
                CaseStatus.valueOf(rs.getString("status")),
                rs.getLong("created_at"),
                rs.getLong("updated_at"),
                warningActive == null ? null : warningActive == 1,
                getLong(rs, "cleared_case_id")
        );
    }

    private static Long getLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
