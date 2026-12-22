package com.apexjungle.database;

import com.apexjungle.database.dao.GiveawayDAO;
import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.dao.ModerationCaseDAO;
import com.apexjungle.database.dao.WarningDAO;
import com.apexjungle.database.model.WelcomeFeature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMigrationTest {

    @TempDir
    Path tempDirectory;

    @Test
    void existingWarningsSurviveTheUpgradeAndCanBeCleared() throws Exception {
        String databasePath = tempDirectory.resolve("legacy.db").toString();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE warnings (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "guild_id TEXT NOT NULL, user_id TEXT NOT NULL, moderator_id TEXT NOT NULL, "
                    + "reason TEXT, created_at INTEGER NOT NULL, active INTEGER NOT NULL DEFAULT 1)");
            statement.execute("INSERT INTO warnings(guild_id,user_id,moderator_id,reason,created_at) "
                    + "VALUES('guild','user','mod','vecchio',1000), ('guild','user','mod','vecchio 2',1001)");
        }

        // Due avvii: la migrazione deve essere ripetibile.
        new Database(databasePath).close();
        Database database = new Database(databasePath);
        try {
            WarningDAO warnings = new WarningDAO(database.getDataSource());
            var active = warnings.listActive("guild", "user");
            assertEquals(2, active.size());
            assertEquals("vecchio 2", active.get(0).reason());
            assertNull(active.get(0).caseId());

            var clear = new ModerationCaseDAO(database.getDataSource(), warnings)
                    .clearWarnings("guild", "user", "mod").orElseThrow();
            assertEquals(2, clear.affectedCount());
        } finally {
            database.close();
        }
    }

    @Test
    void oldWelcomeSettingsAreKeptButStayOffAfterTheUpgrade() throws Exception {
        String databasePath = tempDirectory.resolve("guilds.db").toString();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE guilds (id TEXT PRIMARY KEY, prefix TEXT, locale TEXT, "
                    + "welcome_channel TEXT, welcome_msg TEXT, goodbye_channel TEXT, goodbye_msg TEXT, "
                    + "autorole_id TEXT, modlog_channel TEXT, ticket_category TEXT, ticket_log_channel TEXT, "
                    + "ai_channel TEXT, starboard_channel TEXT, starboard_threshold INTEGER, mute_role TEXT, "
                    + "level_channel TEXT, suggestions_channel TEXT, created_at INTEGER)");
            statement.execute("INSERT INTO guilds(id, welcome_channel, autorole_id) VALUES('guild','10','20')");
        }

        new Database(databasePath).close();
        Database database = new Database(databasePath);
        try {
            GuildDAO guilds = new GuildDAO(database.getDataSource());
            var config = guilds.find("guild").orElseThrow();
            assertEquals("10", config.welcomeChannel());
            assertEquals("20", config.autoroleId());
            for (WelcomeFeature feature : WelcomeFeature.values()) assertFalse(config.enabled(feature));

            guilds.setFeatureEnabled("guild", WelcomeFeature.AUTOROLE, true);
            config = guilds.find("guild").orElseThrow();
            assertTrue(config.enabled(WelcomeFeature.AUTOROLE));
            assertFalse(config.enabled(WelcomeFeature.WELCOME));
        } finally {
            database.close();
        }
    }

    @Test
    void oldGiveawaysAreNeverDrawnAfterTheUpgrade() throws Exception {
        String databasePath = tempDirectory.resolve("giveaways.db").toString();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE giveaways (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "guild_id TEXT NOT NULL, channel_id TEXT NOT NULL, message_id TEXT, host_id TEXT NOT NULL, "
                    + "prize TEXT NOT NULL, winners INTEGER NOT NULL DEFAULT 1, end_at INTEGER NOT NULL, "
                    + "requirements_json TEXT, ended INTEGER NOT NULL DEFAULT 0)");
            statement.execute("INSERT INTO giveaways(guild_id,channel_id,host_id,prize,end_at,ended) "
                    + "VALUES('guild','1','2','vecchio',1000,0), ('guild','1','2','vecchio 2',1000,1)");
        }

        new Database(databasePath).close();
        Database database = new Database(databasePath);
        try {
            GiveawayDAO giveaways = new GiveawayDAO(database.getDataSource());
            assertTrue(giveaways.listPending().isEmpty());
            assertTrue(giveaways.find("guild", 1).isEmpty());

            long id = giveaways.create("guild", "1", "2", "nuovo", 1, 1000, 1).orElseThrow();
            assertEquals(1, giveaways.listPending().size());
            assertEquals("nuovo", giveaways.find("guild", id).orElseThrow().prize());
            assertTrue(giveaways.create("guild", "1", "2", "di troppo", 1, 1000, 1).isEmpty());
        } finally {
            database.close();
        }
    }
}
