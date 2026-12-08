package com.apexjungle.database.dao;

import com.apexjungle.database.Database;
import com.apexjungle.database.model.TicketCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketDAOTest {

    @TempDir
    Path tempDirectory;

    @Test
    void openTicketLookupIsScopedToCategory() throws Exception {
        String databasePath = tempDirectory.resolve("ticket-categories.db").toString();
        Database database = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(database.getDataSource());
            tickets.create("guild", "support-channel", "user", "supporto_generale");
            tickets.create("guild", "minecraft-channel", "user", "supporto_minecraft");

            assertTrue(tickets.findOpenByUser("guild", "user", "supporto_generale").isPresent());
            assertTrue(tickets.findOpenByUser("guild", "user", "supporto_minecraft").isPresent());
            assertFalse(tickets.findOpenByUser("guild", "user", "report_user").isPresent());

            tickets.closeTicket("support-channel", "staff");
            assertFalse(tickets.findOpenByUser("guild", "user", "supporto_generale").isPresent());
            assertTrue(tickets.findOpenByUser("guild", "user", "supporto_minecraft").isPresent());
        } finally {
            database.close();
        }

        Database restartedDatabase = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(restartedDatabase.getDataSource());
            assertFalse(tickets.findOpenByUser("guild", "user", "supporto_generale").isPresent());
            assertTrue(tickets.findOpenByUser("guild", "user", "supporto_minecraft").isPresent());
            assertEquals("closed", tickets.findByChannel("support-channel").orElseThrow().status());
        } finally {
            restartedDatabase.close();
        }
    }

    @Test
    void ticketNumbersAreGlobalPerGuildAndContinueAfterExistingTickets() throws Exception {
        String databasePath = tempDirectory.resolve("ticket-numbers.db").toString();
        Database database = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(database.getDataSource());
            assertEquals(1, tickets.nextTicketNumber("guild-a"));
            tickets.create("guild-a", "first-channel", "user-a", "supporto_generale");
            assertEquals(2, tickets.nextTicketNumber("guild-a"));
            assertEquals(3, tickets.nextTicketNumber("guild-a"));
            assertEquals(1, tickets.nextTicketNumber("guild-b"));

            tickets.create("guild-c", "legacy-channel-1", "user-c", "supporto_generale");
            tickets.create("guild-c", "legacy-channel-2", "user-c", "altro");
            assertEquals(3, tickets.nextTicketNumber("guild-c"));
        } finally {
            database.close();
        }

        Database restartedDatabase = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(restartedDatabase.getDataSource());
            assertEquals(4, tickets.nextTicketNumber("guild-a"));
            assertEquals(4, tickets.nextTicketNumber("guild-c"));
        } finally {
            restartedDatabase.close();
        }
    }

    @Test
    void ticketCanBeClaimedReleasedAndMoved() throws Exception {
        String databasePath = tempDirectory.resolve("ticket-management.db").toString();
        Database database = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(database.getDataSource());
            tickets.create("guild", "channel", "user", "supporto_generale");

            tickets.claim("channel", "staff");
            assertEquals("staff", tickets.findByChannel("channel").orElseThrow().claimedBy());

            tickets.release("channel");
            assertEquals(null, tickets.findByChannel("channel").orElseThrow().claimedBy());

            tickets.move("channel", "report_user");
            assertEquals("report_user", tickets.findByChannel("channel").orElseThrow().category());
        } finally {
            database.close();
        }
    }

    @Test
    void ticketConfigurationIsStoredAndLoadedForDiscordSetup() throws Exception {
        String databasePath = tempDirectory.resolve("ticket-config.db").toString();
        Database database = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(database.getDataSource());
            tickets.saveSetting("guild", "staff_role_id", "staff-id");
            tickets.saveCategory(new TicketCategory(
                    "guild", "supporto_generale", "Supporto Test", "📩",
                    "category-id", "transcript-id", true, 1));

            assertEquals("staff-id",
                    tickets.getSetting("guild", "staff_role_id").orElseThrow());
            TicketCategory category =
                    tickets.findCategory("guild", "supporto_generale").orElseThrow();
            assertEquals("Supporto Test", category.label());
            assertEquals("category-id", category.discordCategoryId());
            assertEquals("transcript-id", category.transcriptChannelId());
        } finally {
            database.close();
        }

        Database restartedDatabase = new Database(databasePath);
        try {
            TicketDAO tickets = new TicketDAO(restartedDatabase.getDataSource());
            assertEquals("staff-id",
                    tickets.getSetting("guild", "staff_role_id").orElseThrow());
            assertTrue(tickets.findCategory("guild", "supporto_generale").isPresent());
        } finally {
            restartedDatabase.close();
        }
    }

    @Test
    void inactiveCustomCategoryRemainsEditableButIsNotShownAsAnOpenOption() throws Exception {
        Database database = new Database(tempDirectory.resolve("inactive-category.db").toString());
        try {
            TicketDAO tickets = new TicketDAO(database.getDataSource());
            tickets.saveCategory(new TicketCategory(
                    "guild", "random-category", "Categoria casuale", "🎲",
                    "category-id", "transcript-id", false, 1));

            assertFalse(tickets.listCategories("guild").stream()
                    .anyMatch(category -> category.key().equals("random-category")));
            assertFalse(tickets.findCategory("guild", "random-category")
                    .orElseThrow().active());
        } finally {
            database.close();
        }
    }
}
