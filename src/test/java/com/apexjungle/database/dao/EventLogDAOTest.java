package com.apexjungle.database.dao;

import com.apexjungle.database.Database;
import com.apexjungle.database.model.EventLogSettings;
import com.apexjungle.database.model.LogEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventLogDAOTest {

    @TempDir
    Path tempDirectory;

    @Test
    void unconfiguredGuildUsesQuietDefaults() throws Exception {
        Database database = new Database(tempDirectory.resolve("log.db").toString());
        try {
            EventLogSettings settings = new EventLogDAO(database.getDataSource()).load("guild");
            assertNull(settings.channelId());
            assertFalse(settings.includeContent());
            assertEquals(EnumSet.complementOf(EnumSet.of(LogEventType.ROLE, LogEventType.VOICE)),
                    settings.enabledTypes());
            assertFalse(settings.logs(LogEventType.BAN), "Senza canale nessun evento è attivo");
        } finally {
            database.close();
        }
    }

    @Test
    void settingsArePersistedPerGuildAndIndependently() throws Exception {
        String path = tempDirectory.resolve("log.db").toString();
        Database database = new Database(path);
        try {
            EventLogDAO dao = new EventLogDAO(database.getDataSource());
            // L'evento può essere configurato prima del canale: la riga padre viene creata insieme.
            dao.setTypeEnabled("guild", LogEventType.VOICE, true);
            dao.setTypeEnabled("guild", LogEventType.BAN, false);
            dao.setTypeEnabled("guild", LogEventType.BAN, false);
            dao.setChannel("guild", "500");
            dao.setIncludeContent("guild", true);
            dao.setChannel("other", "900");
        } finally {
            database.close();
        }
        Database restarted = new Database(path);
        try {
            EventLogDAO dao = new EventLogDAO(restarted.getDataSource());
            EventLogSettings settings = dao.load("guild");
            assertEquals("500", settings.channelId());
            assertTrue(settings.includeContent());
            assertTrue(settings.logs(LogEventType.VOICE));
            assertFalse(settings.logs(LogEventType.BAN));
            assertTrue(settings.logs(LogEventType.TIMEOUT));

            assertFalse(dao.load("other").includeContent());
            assertFalse(dao.load("other").logs(LogEventType.VOICE));

            dao.setChannel("guild", null);
            assertFalse(dao.load("guild").logs(LogEventType.VOICE));
            assertTrue(dao.load("guild").includeContent());
        } finally {
            restarted.close();
        }
    }
}
