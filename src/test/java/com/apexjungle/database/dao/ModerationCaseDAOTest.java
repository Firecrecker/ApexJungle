package com.apexjungle.database.dao;

import com.apexjungle.database.Database;
import com.apexjungle.database.model.CaseStatus;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.database.model.ModerationCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationCaseDAOTest {

    @TempDir
    Path tempDirectory;

    private Database database;
    private WarningDAO warnings;
    private ModerationCaseDAO cases;

    @BeforeEach
    void openDatabase() throws Exception {
        database = new Database(tempDirectory.resolve("moderation.db").toString());
        warnings = new WarningDAO(database.getDataSource());
        cases = new ModerationCaseDAO(database.getDataSource(), warnings);
    }

    @AfterEach
    void closeDatabase() {
        database.close();
    }

    @Test
    void openedCaseIsPendingAndKeepsItsData() throws Exception {
        ModerationCase opened = cases.open("guild", "user", "mod",
                ModerationAction.TIMEOUT, "spam", 600L, null);

        ModerationCase stored = cases.find("guild", opened.id()).orElseThrow();
        assertEquals(opened, stored);
        assertEquals(CaseStatus.PENDING, stored.status());
        assertEquals("user", stored.userId());
        assertEquals("mod", stored.moderatorId());
        assertEquals(ModerationAction.TIMEOUT, stored.action());
        assertEquals("spam", stored.reason());
        assertEquals(600L, stored.durationSeconds());
        assertNull(stored.affectedCount());
        assertTrue(stored.createdAt() > 0);
    }

    @Test
    void completingRecordsTheAffectedCount() throws Exception {
        ModerationCase opened = cases.open("guild", null, "mod",
                ModerationAction.PURGE, null, null, "channel");

        ModerationCase completed = cases.complete(opened, 42);

        assertEquals(CaseStatus.COMPLETED, completed.status());
        assertEquals(42, completed.affectedCount());
        assertNull(completed.userId());
        assertEquals("channel", completed.channelId());
        assertEquals(completed, cases.find("guild", opened.id()).orElseThrow());
    }

    @Test
    void aClosedCaseCannotChangeOutcome() throws Exception {
        ModerationCase opened = cases.open("guild", "user", "mod",
                ModerationAction.KICK, null, null, null);
        cases.fail(opened);

        assertThrows(java.sql.SQLException.class, () -> cases.complete(opened, null));
        assertEquals(CaseStatus.FAILED, cases.find("guild", opened.id()).orElseThrow().status());
    }

    @Test
    void casesAreNotVisibleFromAnotherGuild() throws Exception {
        ModerationCase opened = cases.open("guild", "user", "mod",
                ModerationAction.BAN, null, null, null);

        assertTrue(cases.find("other-guild", opened.id()).isEmpty());
        assertTrue(cases.listByUser("other-guild", "user", 10).isEmpty());
        assertEquals(0, cases.countByUser("other-guild", "user"));
    }

    @Test
    void userHistoryIsNewestFirstAndLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            cases.open("guild", "user", "mod", ModerationAction.KICK, "n" + i, null, null);
        }
        cases.open("guild", "someone-else", "mod", ModerationAction.KICK, "x", null, null);

        List<String> reasons = cases.listByUser("guild", "user", 3).stream()
                .map(ModerationCase::reason).toList();
        assertEquals(List.of("n4", "n3", "n2"), reasons);
        assertEquals(5, cases.countByUser("guild", "user"));
    }

    @Test
    void warnCreatesOneCaseLinkedToOneActiveWarning() throws Exception {
        ModerationCase warn = cases.warn("guild", "user", "mod", "insulti");

        assertEquals(CaseStatus.COMPLETED, warn.status());
        assertEquals(ModerationAction.WARN, warn.action());
        assertEquals(Boolean.TRUE, warn.warningActive());
        var active = warnings.listActive("guild", "user");
        assertEquals(1, active.size());
        assertEquals(warn.id(), active.get(0).caseId());
        assertEquals("insulti", active.get(0).reason());
        assertEquals(warn, cases.find("guild", warn.id()).orElseThrow());
    }

    @Test
    void clearingWarningsKeepsTheirHistory() throws Exception {
        ModerationCase first = cases.warn("guild", "user", "mod", "uno");
        ModerationCase second = cases.warn("guild", "user", "mod", "due");
        ModerationCase otherUser = cases.warn("guild", "other", "mod", "tre");
        ModerationCase otherGuild = cases.warn("guild-2", "user", "mod", "quattro");

        ModerationCase clear = cases.clearWarnings("guild", "user", "admin").orElseThrow();

        assertEquals(ModerationAction.CLEARWARNS, clear.action());
        assertEquals(CaseStatus.COMPLETED, clear.status());
        assertEquals(2, clear.affectedCount());
        assertTrue(warnings.listActive("guild", "user").isEmpty());
        for (ModerationCase original : List.of(first, second)) {
            ModerationCase stored = cases.find("guild", original.id()).orElseThrow();
            assertEquals(Boolean.FALSE, stored.warningActive());
            assertEquals(clear.id(), stored.clearedByCaseId());
            assertEquals(original.reason(), stored.reason());
        }
        assertEquals(3, cases.countByUser("guild", "user"));
        assertEquals(Boolean.TRUE, cases.find("guild", otherUser.id()).orElseThrow().warningActive());
        assertEquals(Boolean.TRUE, cases.find("guild-2", otherGuild.id()).orElseThrow().warningActive());
    }

    @Test
    void clearingWithoutActiveWarningsCreatesNoCase() throws Exception {
        assertTrue(cases.clearWarnings("guild", "user", "mod").isEmpty());
        assertEquals(0, cases.countByUser("guild", "user"));
    }

    @Test
    void concurrentClearsRevokeEachWarningOnce() throws Exception {
        for (int i = 0; i < 5; i++) cases.warn("guild", "user", "mod", null);
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                futures.add(pool.submit(() -> cases.clearWarnings("guild", "user", "mod").isPresent()));
            }
            int succeeded = 0;
            for (Future<Boolean> future : futures) if (future.get()) succeeded++;
            assertEquals(1, succeeded);
            assertEquals(6, cases.countByUser("guild", "user"));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedWarnLeavesNeitherCaseNorWarning() throws Exception {
        try (var connection = database.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE TRIGGER reject_warning BEFORE INSERT ON warnings "
                    + "BEGIN SELECT RAISE(ABORT, 'rifiutato'); END");
        }

        assertThrows(java.sql.SQLException.class, () -> cases.warn("guild", "user", "mod", null));
        assertEquals(0, cases.countByUser("guild", "user"));
        assertFalse(cases.find("guild", 1).isPresent());
    }
}
