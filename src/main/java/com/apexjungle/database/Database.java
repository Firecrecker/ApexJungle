package com.apexjungle.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.apexjungle.database.model.WelcomeFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Gestisce la connessione al database SQLite tramite pool HikariCP
 * e applica lo schema definito in /Schema.sql al primo avvio.
 */
public class Database {

    private static final Logger log = LoggerFactory.getLogger(Database.class);

    private final HikariDataSource dataSource;

    public Database(String dbPath) throws IOException, SQLException {
        Path path = Path.of(dbPath);
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }

        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl("jdbc:sqlite:" + dbPath);
        cfg.setDriverClassName("org.sqlite.JDBC");
        cfg.setMaximumPoolSize(4);
        cfg.setMinimumIdle(1);
        cfg.setPoolName("ApexJungle-pool");
        cfg.setConnectionTimeout(10_000);
        cfg.setConnectionInitSql("PRAGMA foreign_keys = ON");

        this.dataSource = new HikariDataSource(cfg);
        initSchema();
        applyMigrations();
        migrateWarnings();
        migrateWelcomeFeatures();
        migrateGiveaways();
        log.info("Database inizializzato: {}", dbPath);
    }

    private void initSchema() throws SQLException, IOException {
        try (InputStream in = Database.class.getResourceAsStream("/Schema.sql")) {
            if (in == null) {
                throw new IOException("Schema.sql non trovato nel classpath");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
                 Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {

                StringBuilder sb = new StringBuilder();
                String line;
                int executed = 0;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("--")) continue;
                    sb.append(line).append('\n');
                    if (trimmed.endsWith(";")) {
                        String sql = sb.toString().trim();
                        sql = sql.substring(0, sql.length() - 1);
                        if (!sql.isBlank()) {
                            stmt.execute(sql);
                            executed++;
                        }
                        sb.setLength(0);
                    }
                }
                log.info("Schema applicato: {} statement eseguiti", executed);
            }
        }
    }

    /**
     * Migrazioni: aggiunge colonne alle tabelle esistenti senza rompere i dati.
     * Viene eseguito ad ogni avvio; se la colonna esiste già, ignora l'errore.
     */
    private void applyMigrations() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            try {
                stmt.execute("ALTER TABLE embeds ADD COLUMN buttons_json TEXT");
                log.info("Migrazione: aggiunta colonna buttons_json a embeds");
            } catch (SQLException e) {
                // Colonna già esistente: nessuna azione
            }
            String[] migrations = {
                    "ALTER TABLE tickets ADD COLUMN priority TEXT",
                    "ALTER TABLE tickets ADD COLUMN topic TEXT",
                    "ALTER TABLE tickets ADD COLUMN closed_reason TEXT",
                    "ALTER TABLE tickets ADD COLUMN last_activity INTEGER"
            };
            for (String migration : migrations) {
                try {
                    stmt.execute(migration);
                } catch (SQLException e) {
                    // Colonna già esistente: nessuna azione
                }
            }
            stmt.execute("CREATE TABLE IF NOT EXISTS ticket_tags (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "guild_id TEXT NOT NULL, name TEXT NOT NULL, content TEXT NOT NULL, " +
                    "created_at INTEGER NOT NULL, UNIQUE(guild_id, name))");
        } catch (SQLException e) {
            log.warn("Errore durante la migrazione", e);
        }
    }

    /**
     * Collega i warning ai case di moderazione. A differenza di {@link #applyMigrations()}
     * verifica le colonne esistenti e interrompe l'avvio in caso di errore reale.
     */
    private void migrateWarnings() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String column : new String[]{"case_id", "cleared_case_id"}) {
                if (hasColumn(stmt, "warnings", column)) continue;
                stmt.execute("ALTER TABLE warnings ADD COLUMN " + column
                        + " INTEGER REFERENCES moderation_cases(id)");
                log.info("Migrazione: aggiunta colonna {} a warnings", column);
            }
            stmt.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_warnings_case ON warnings(case_id)");
        }
    }

    /** Le funzioni partono spente: valori lasciati da versioni precedenti non devono attivarsi da soli. */
    private void migrateWelcomeFeatures() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            for (WelcomeFeature feature : WelcomeFeature.values()) {
                if (hasColumn(stmt, "guilds", feature.enabledColumn)) continue;
                stmt.execute("ALTER TABLE guilds ADD COLUMN " + feature.enabledColumn
                        + " INTEGER NOT NULL DEFAULT 0");
                log.info("Migrazione: aggiunta colonna {} a guilds", feature.enabledColumn);
            }
        }
    }

    /** created_at resta vuota nelle righe esistenti: i vecchi giveaway non vanno estratti. */
    private void migrateGiveaways() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String[] column : new String[][]{
                    {"created_at", "INTEGER"}, {"announced", "INTEGER NOT NULL DEFAULT 0"}}) {
                if (hasColumn(stmt, "giveaways", column[0])) continue;
                stmt.execute("ALTER TABLE giveaways ADD COLUMN " + column[0] + " " + column[1]);
                log.info("Migrazione: aggiunta colonna {} a giveaways", column[0]);
            }
        }
    }

    private static boolean hasColumn(Statement stmt, String table, String column) throws SQLException {
        try (ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return true;
            }
        }
        return false;
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}