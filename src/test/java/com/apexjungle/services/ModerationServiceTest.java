package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.dao.ModerationCaseDAO;
import com.apexjungle.database.dao.WarningDAO;
import com.apexjungle.database.model.CaseStatus;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.services.FakeDiscord.FakeMember;
import com.apexjungle.services.ModerationService.LogResult;
import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.MessageType;
import net.dv8tion.jda.api.requests.ErrorResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationServiceTest {

    private static final String GUILD = FakeDiscord.GUILD_ID;

    @TempDir
    Path tempDirectory;

    private Database database;
    private GuildDAO guilds;
    private WarningDAO warnings;
    private ModerationCaseDAO cases;
    private MessageCache messages;
    private ModerationService service;
    private FakeDiscord discord;
    private FakeMember moderator;
    private FakeMember target;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(tempDirectory.resolve("service.db").toString());
        guilds = new GuildDAO(database.getDataSource());
        warnings = new WarningDAO(database.getDataSource());
        cases = new ModerationCaseDAO(database.getDataSource(), warnings);
        messages = new MessageCache();
        service = new ModerationService(guilds, warnings, cases, messages);
        discord = new FakeDiscord();
        discord.bot.permissions.addAll(List.of(Permission.MODERATE_MEMBERS, Permission.KICK_MEMBERS,
                Permission.BAN_MEMBERS, Permission.MESSAGE_MANAGE, Permission.MESSAGE_HISTORY,
                Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS));
        moderator = discord.member("2", 20, Permission.MODERATE_MEMBERS, Permission.KICK_MEMBERS,
                Permission.BAN_MEMBERS, Permission.MESSAGE_MANAGE);
        target = discord.member("3", 10);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private void assertRefused(String expectedText, Executable action) throws Exception {
        ModerationException error = assertThrows(ModerationException.class, action);
        assertTrue(error.getMessage().contains(expectedText), error.getMessage());
        assertTrue(discord.requests.isEmpty(), "Nessuna richiesta deve raggiungere Discord");
        assertEquals(0, cases.countByUser(GUILD, "3"), "Un'azione rifiutata non crea case");
    }

    // ---- Permessi e gerarchia ----

    @Test
    void everyOperationChecksTheModeratorPermission() throws Exception {
        FakeMember plain = discord.member("9", 40);
        for (Executable action : List.<Executable>of(
                () -> service.warn(plain.proxy, target.user, null),
                () -> service.clearWarnings(plain.proxy, target.user),
                () -> service.listWarnings(plain.proxy, target.user),
                () -> service.listCases(plain.proxy, target.user, 10),
                () -> service.findCase(plain.proxy, 1),
                () -> service.timeout(plain.proxy, target.user, Duration.ofMinutes(1), null),
                () -> service.kick(plain.proxy, target.user, null),
                () -> service.ban(plain.proxy, target.user, null, 0),
                () -> service.unban(plain.proxy, target.user),
                () -> service.purge(plain.proxy, discord.channel, 1, null),
                () -> service.setLogChannel(plain.proxy, discord.logChannel()),
                () -> service.getLogChannelId(plain.proxy))) {
            assertRefused("permesso", action);
        }
    }

    @Test
    void administratorsAreStillBoundByRoleHierarchy() throws Exception {
        FakeMember admin = discord.member("4", 10, Permission.ADMINISTRATOR);
        assertRefused("pari o superiore", () -> service.ban(admin.proxy, target.user, null, 0));
        assertRefused("pari o superiore", () -> service.warn(admin.proxy, target.user, null));
    }

    @Test
    void ownerBotAndSelfCannotBeTargeted() throws Exception {
        FakeMember owner = discord.member("5", 1);
        owner.owner = true;
        assertRefused("proprietario", () -> service.kick(moderator.proxy, owner.user, null));
        assertRefused("te stesso", () -> service.kick(moderator.proxy, moderator.user, null));
        assertRefused("ApexJungle", () -> service.kick(moderator.proxy, discord.bot.user, null));
    }

    @Test
    void theBotNeedsItsOwnPermissionAndAHigherRole() throws Exception {
        discord.bot.permissions.remove(Permission.KICK_MEMBERS);
        assertRefused("bot", () -> service.kick(moderator.proxy, target.user, null));

        FakeMember owner = discord.member("5", 99);
        owner.owner = true;
        FakeMember high = discord.member("6", 60);
        assertRefused("ruolo del bot", () -> service.ban(owner.proxy, high.user, null, 0));
    }

    @Test
    void administratorsCannotBeTimedOut() throws Exception {
        FakeMember owner = discord.member("5", 99);
        owner.owner = true;
        FakeMember admin = discord.member("6", 10, Permission.ADMINISTRATOR);
        assertRefused("amministratori",
                () -> service.timeout(owner.proxy, admin.user, Duration.ofMinutes(5), null));
    }

    // ---- Validazione ----

    @Test
    void invalidInputIsRefusedBeforeAnyRequest() throws Exception {
        assertRefused("motivo", () -> service.warn(moderator.proxy, target.user, "x".repeat(501)));
        assertRefused("durata", () -> service.timeout(moderator.proxy, target.user, Duration.ofDays(29), null));
        assertRefused("durata", () -> service.timeout(moderator.proxy, target.user, Duration.ZERO, null));
        assertRefused("giorni", () -> service.ban(moderator.proxy, target.user, null, 8));
        assertRefused("giorni", () -> service.ban(moderator.proxy, target.user, null, -1));
        assertRefused("100", () -> service.purge(moderator.proxy, discord.channel, 101, null));
        assertRefused("100", () -> service.purge(moderator.proxy, discord.channel, 0, null));
        assertRefused("non è nel server", () -> service.warn(moderator.proxy, FakeDiscord.user("77"), null));
    }

    // ---- Azioni ----

    @Test
    void warnIsStoredAndLogged() throws Exception {
        guilds.setModlogChannel(GUILD, FakeDiscord.LOG_CHANNEL_ID);

        var outcome = service.warn(moderator.proxy, target.user, "  spam  ");

        assertEquals("spam", outcome.moderationCase().reason());
        assertEquals(LogResult.SENT, outcome.logResult());
        assertEquals(1, discord.logEmbeds.size());
        assertEquals(1, warnings.countActive(GUILD, "3"));
    }

    @Test
    void missingOrBrokenLogChannelIsReportedWithoutUndoingTheAction() throws Exception {
        assertEquals(LogResult.NOT_CONFIGURED,
                service.warn(moderator.proxy, target.user, null).logResult());

        guilds.setModlogChannel(GUILD, FakeDiscord.LOG_CHANNEL_ID);
        discord.logChannelFails = true;
        assertEquals(LogResult.FAILED, service.warn(moderator.proxy, target.user, null).logResult());

        guilds.setModlogChannel(GUILD, "404");
        assertEquals(LogResult.FAILED, service.warn(moderator.proxy, target.user, null).logResult());
        assertEquals(3, warnings.countActive(GUILD, "3"));
    }

    @Test
    void timeoutKickAndBanReachDiscordAndCompleteTheirCase() throws Exception {
        var timeout = service.timeout(moderator.proxy, target.user, Duration.ofMinutes(10), "a").moderationCase();
        var kick = service.kick(moderator.proxy, target.user, "b").moderationCase();
        // Dopo l'espulsione l'utente non è più membro: il ban resta possibile.
        var ban = service.ban(moderator.proxy, target.user, "c", 3).moderationCase();
        var unban = service.unban(moderator.proxy, target.user).moderationCase();

        assertEquals(List.of("timeout 3 PT10M", "kick 3", "ban 3 giorni=3", "unban 3"), discord.requests);
        for (var done : List.of(timeout, kick, ban, unban)) {
            assertEquals(CaseStatus.COMPLETED, cases.find(GUILD, done.id()).orElseThrow().status());
        }
        assertEquals(600L, timeout.durationSeconds());
        assertTrue(discord.auditReasons.get(2).contains("#" + ban.id()));
        assertTrue(discord.auditReasons.get(2).contains("c"));
        assertTrue(discord.auditReasons.stream().allMatch(reason -> reason.length() <= 512));
    }

    @Test
    void discordRefusalMarksTheCaseAsFailed() throws Exception {
        discord.nextFailure = FakeDiscord.refused(ErrorResponse.MISSING_PERMISSIONS, 403);

        var error = assertThrows(ModerationException.class,
                () -> service.kick(moderator.proxy, target.user, null));

        var stored = cases.listByUser(GUILD, "3", 1).get(0);
        assertEquals(CaseStatus.FAILED, stored.status());
        assertTrue(error.getMessage().contains("#" + stored.id()), error.getMessage());
    }

    @Test
    void lostConnectionLeavesTheOutcomeUnconfirmed() throws Exception {
        for (RuntimeException failure : List.of(FakeDiscord.connectionLost(),
                FakeDiscord.refused(ErrorResponse.SERVER_ERROR, 502))) {
            discord.nextFailure = failure;
            var error = assertThrows(ModerationException.class,
                    () -> service.kick(moderator.proxy, target.user, null));
            assertTrue(error.getMessage().contains("non confermato"), error.getMessage());
            assertEquals(CaseStatus.PENDING, cases.listByUser(GUILD, "3", 1).get(0).status());
        }
    }

    @Test
    void banAndUnbanRequireTheOppositeState() throws Exception {
        assertRefused("non è bannato", () -> service.unban(moderator.proxy, target.user));
        discord.bans.add("3");
        assertRefused("già bannato", () -> service.ban(moderator.proxy, target.user, null, 0));
    }

    @Test
    void simultaneousBansAreExecutedOnce() throws Exception {
        var pool = Executors.newFixedThreadPool(6);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        service.ban(moderator.proxy, target.user, null, 0);
                        return true;
                    } catch (ModerationException alreadyBanned) {
                        return false;
                    }
                }));
            }
            int succeeded = 0;
            for (Future<Boolean> future : futures) if (future.get()) succeeded++;
            assertEquals(1, succeeded);
            assertEquals(1, discord.requests.size());
            assertEquals(1, cases.countByUser(GUILD, "3"));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void clearWarningsReportsWhenThereIsNothingToClear() throws Exception {
        assertRefused("warning attivi", () -> service.clearWarnings(moderator.proxy, target.user));
        service.warn(moderator.proxy, target.user, null);
        assertEquals(1, service.clearWarnings(moderator.proxy, target.user).moderationCase().affectedCount());
    }

    // ---- Purge ----

    @Test
    void purgeSkipsOldSystemAndOtherUsersMessages() throws Exception {
        OffsetDateTime now = OffsetDateTime.now();
        discord.message("11", "3", now, MessageType.DEFAULT);
        discord.message("12", "8", now, MessageType.DEFAULT);
        discord.message("13", "3", now, MessageType.RECIPIENT_ADD);
        discord.message("14", "3", now.minusDays(1), MessageType.DEFAULT);
        discord.message("15", "3", now.minusDays(15), MessageType.DEFAULT);

        var purge = service.purge(moderator.proxy, discord.channel, 100, target.user).moderationCase();

        assertEquals(List.of("bulk [11, 14]"), discord.requests);
        assertEquals(2, purge.affectedCount());
        assertEquals(ModerationAction.PURGE, purge.action());
        assertEquals("600", purge.channelId());
        assertEquals("3", purge.userId());
    }

    @Test
    void purgeStopsAtTheRequestedAmountAndHandlesASingleMessage() throws Exception {
        for (int i = 11; i < 15; i++) {
            discord.message("" + i, "3", OffsetDateTime.now(), MessageType.DEFAULT);
        }
        assertEquals(1, service.purge(moderator.proxy, discord.channel, 1, null)
                .moderationCase().affectedCount());
        service.purge(moderator.proxy, discord.channel, 3, null);
        assertEquals(List.of("delete 11", "bulk [11, 12, 13]"), discord.requests);
    }

    @Test
    void purgedMessagesAreExcludedFromTheEventLogUnlessThePurgeFails() throws Exception {
        discord.message("11", "3", OffsetDateTime.now(), MessageType.DEFAULT);
        service.purge(moderator.proxy, discord.channel, 1, null);
        assertTrue(messages.isDeletionSuppressed("11"));

        discord.history.clear();
        discord.message("12", "3", OffsetDateTime.now(), MessageType.DEFAULT);
        discord.nextFailure = FakeDiscord.refused(ErrorResponse.MISSING_PERMISSIONS, 403);
        assertThrows(ModerationException.class, () -> service.purge(moderator.proxy, discord.channel, 1, null));
        assertFalse(messages.isDeletionSuppressed("12"));
    }

    @Test
    void purgeWithoutEligibleMessagesCreatesNoCase() throws Exception {
        assertRefused("Nessun messaggio", () -> service.purge(moderator.proxy, discord.channel, 10, target.user));
    }

    @Test
    void purgeOfAHigherMembersMessagesIsRefused() throws Exception {
        FakeMember higher = discord.member("7", 30);
        assertRefused("pari o superiore",
                () -> service.purge(moderator.proxy, discord.channel, 10, higher.user));
    }

    // ---- Configurazione ----

    @Test
    void logChannelIsConfigurableOnlyByAdministratorsAndPerGuild() throws Exception {
        assertRefused("permesso", () -> service.setLogChannel(moderator.proxy, discord.logChannel()));
        FakeMember admin = discord.member("4", 10, Permission.ADMINISTRATOR);
        service.setLogChannel(admin.proxy, discord.logChannel());
        assertEquals(FakeDiscord.LOG_CHANNEL_ID, service.getLogChannelId(admin.proxy).orElseThrow());
        assertTrue(guilds.find("other-guild").isEmpty());
        service.setLogChannel(admin.proxy, null);
        assertTrue(service.getLogChannelId(admin.proxy).isEmpty());
    }
}
