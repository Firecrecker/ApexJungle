package com.apexjungle.database.dao;

import com.apexjungle.database.model.Giveaway;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Le righe senza created_at appartengono a versioni precedenti e vengono ignorate. */
public class GiveawayDAO {

    private static final String NOW = "CAST(strftime('%s','now') AS INTEGER)";

    private final DataSource ds;

    public GiveawayDAO(DataSource ds) {
        this.ds = ds;
    }

    /** @return l'ID, oppure vuoto se il server ha già maxActive giveaway attivi */
    public Optional<Long> create(String guildId, String channelId, String hostId, String prize,
                                 int winners, long endAt, int maxActive) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO giveaways(guild_id, channel_id, host_id, prize, winners, end_at, created_at) " +
                             "SELECT ?,?,?,?,?,?," + NOW + " WHERE (SELECT COUNT(*) FROM giveaways " +
                             "WHERE guild_id=? AND ended=0 AND created_at IS NOT NULL) < ?",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, guildId);
            ps.setString(2, channelId);
            ps.setString(3, hostId);
            ps.setString(4, prize);
            ps.setInt(5, winners);
            ps.setLong(6, endAt);
            ps.setString(7, guildId);
            ps.setInt(8, maxActive);
            if (ps.executeUpdate() == 0) return Optional.empty();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return Optional.of(keys.getLong(1));
            }
        }
        throw new SQLException("ID del giveaway non restituito");
    }

    public void setMessageId(long giveawayId, String messageId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE giveaways SET message_id=? WHERE id=?")) {
            ps.setString(1, messageId);
            ps.setLong(2, giveawayId);
            ps.executeUpdate();
        }
    }

    /** Elimina un giveaway che non è stato possibile pubblicare. */
    public void delete(long giveawayId) throws SQLException {
        try (Connection c = ds.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                for (String sql : new String[]{"DELETE FROM giveaway_entries WHERE giveaway_id=?",
                        "DELETE FROM giveaways WHERE id=?"}) {
                    try (PreparedStatement ps = c.prepareStatement(sql)) {
                        ps.setLong(1, giveawayId);
                        ps.executeUpdate();
                    }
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

    public Optional<Giveaway> find(String guildId, long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM giveaways WHERE id=? AND guild_id=? AND created_at IS NOT NULL")) {
            ps.setLong(1, id);
            ps.setString(2, guildId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return Optional.of(map(rs));
            }
        }
        return Optional.empty();
    }

    /** Giveaway scaduti da estrarre, o già estratti il cui risultato non è stato pubblicato. */
    public List<Giveaway> listPending() throws SQLException {
        List<Giveaway> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM giveaways WHERE created_at IS NOT NULL AND " +
                             "((ended=0 AND end_at <= " + NOW + ") OR (ended=1 AND announced=0)) ORDER BY end_at");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(map(rs));
        }
        return out;
    }

    /** Anticipa la scadenza ad adesso: da qui iscrizioni e ritiri sono chiusi. */
    public void expire(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE giveaways SET end_at=" + NOW +
                     " WHERE id=? AND ended=0 AND end_at > " + NOW)) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    /**
     * Salva insieme chiusura e vincitori.
     * @return false se il giveaway era già chiuso: i vincitori indicati non vengono salvati
     */
    public boolean close(long id, List<String> winners) throws SQLException {
        try (Connection c = ds.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE giveaways SET ended=1 WHERE id=? AND ended=0")) {
                    ps.setLong(1, id);
                    if (ps.executeUpdate() == 0) {
                        c.rollback();
                        return false;
                    }
                }
                insertWinners(c, id, winners);
                c.commit();
                return true;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(oldAutoCommit);
            }
        }
    }

    /** @return i soli vincitori aggiunti, senza quelli già estratti da un reroll contemporaneo */
    public List<String> addWinners(long id, List<String> winners) throws SQLException {
        try (Connection c = ds.getConnection()) {
            boolean oldAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                List<String> added = insertWinners(c, id, winners);
                c.commit();
                return added;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(oldAutoCommit);
            }
        }
    }

    private static List<String> insertWinners(Connection c, long id, List<String> winners) throws SQLException {
        List<String> added = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT OR IGNORE INTO giveaway_winners(giveaway_id, user_id, drawn_at) VALUES(?,?," + NOW + ")")) {
            for (String winner : winners) {
                ps.setLong(1, id);
                ps.setString(2, winner);
                if (ps.executeUpdate() == 1) added.add(winner);
            }
        }
        return added;
    }

    public List<String> winners(long id) throws SQLException {
        return userIds("SELECT user_id FROM giveaway_winners WHERE giveaway_id=? ORDER BY rowid", id);
    }

    public void markAnnounced(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE giveaways SET announced=1 WHERE id=?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    /** @return false se l'utente è già iscritto o le iscrizioni sono chiuse */
    public boolean addEntry(String guildId, long giveawayId, String userId) throws SQLException {
        return changeEntry("INSERT OR IGNORE INTO giveaway_entries(user_id, giveaway_id) " +
                "SELECT ?, id FROM giveaways WHERE id=? AND guild_id=? AND ended=0 " +
                "AND created_at IS NOT NULL AND end_at > " + NOW, guildId, giveawayId, userId);
    }

    /** @return false se l'utente non è iscritto o le iscrizioni sono chiuse */
    public boolean removeEntry(String guildId, long giveawayId, String userId) throws SQLException {
        return changeEntry("DELETE FROM giveaway_entries WHERE user_id=? AND giveaway_id=(" +
                "SELECT id FROM giveaways WHERE id=? AND guild_id=? AND ended=0 " +
                "AND created_at IS NOT NULL AND end_at > " + NOW + ")", guildId, giveawayId, userId);
    }

    private boolean changeEntry(String sql, String guildId, long giveawayId, String userId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, userId);
            ps.setLong(2, giveawayId);
            ps.setString(3, guildId);
            return ps.executeUpdate() == 1;
        }
    }

    public List<String> getEntries(long giveawayId) throws SQLException {
        return userIds("SELECT user_id FROM giveaway_entries WHERE giveaway_id=?", giveawayId);
    }

    private List<String> userIds(String sql, long giveawayId) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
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
                rs.getInt("ended") == 1,
                rs.getInt("announced") == 1
        );
    }
}
