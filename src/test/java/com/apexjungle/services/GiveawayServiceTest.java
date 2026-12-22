package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.GiveawayDAO;
import com.apexjungle.database.model.Giveaway;
import com.apexjungle.services.FakeDiscord.FakeMember;
import com.apexjungle.services.GiveawayService.Entry;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import net.dv8tion.jda.api.utils.messages.MessageEditData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GiveawayServiceTest {

    private static final Duration HOUR = Duration.ofHours(1);

    @TempDir
    Path tempDirectory;

    private Database database;
    private GiveawayDAO dao;
    private GiveawayService service;
    private FakeDiscord discord;
    private FakeMember staff;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(tempDirectory.resolve("giveaway.db").toString());
        dao = new GiveawayDAO(database.getDataSource());
        service = new GiveawayService(dao);
        discord = new FakeDiscord();
        discord.bot.permissions.addAll(List.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_EMBED_LINKS));
        staff = discord.member("4", 30, Permission.MANAGE_SERVER);
    }

    @AfterEach
    void tearDown() {
        service.stop();
        database.close();
    }

    /** Crea un giveaway con i partecipanti indicati, già presenti nel server. */
    private long giveaway(int winners, String... participants) throws Exception {
        long id = service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, winners).id();
        discord.messages.clear();
        for (String participant : participants) {
            discord.member(participant, 0);
            assertEquals(Entry.JOINED, service.join(FakeDiscord.GUILD_ID, participant, id));
        }
        return id;
    }

    private void check() {
        service.checkPending(guildId -> FakeDiscord.GUILD_ID.equals(guildId) ? discord.guild : null);
    }

    // ---- Creazione ----

    @Test
    void creatingPublishesTheMessageWithItsButton() throws Exception {
        Giveaway giveaway = service.create(staff.proxy, discord.logChannel(), "  Nitro ", HOUR, 2);
        MessageCreateData message = discord.messages.get(0);
        assertTrue(message.getEmbeds().get(0).getTitle().contains("Nitro"));
        assertTrue(message.getEmbeds().get(0).getFooter().getText().contains("#" + giveaway.id()));
        assertEquals("giveaway:join:" + giveaway.id(), message.getComponents().get(0).getButtons().get(0).getId());
        assertEquals(FakeDiscord.SENT_MESSAGE_ID,
                dao.find(FakeDiscord.GUILD_ID, giveaway.id()).orElseThrow().messageId());
    }

    @Test
    void invalidRequestsAreRefused() {
        FakeMember plain = discord.member("9", 40, Permission.MANAGE_CHANNEL);
        assertRefused(() -> service.create(plain.proxy, discord.logChannel(), "Nitro", HOUR, 1));
        assertRefused(() -> service.end(plain.proxy, 1));
        assertRefused(() -> service.reroll(plain.proxy, 1, 1));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "  ", HOUR, 1));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "x".repeat(201), HOUR, 1));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", Duration.ofSeconds(59), 1));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", Duration.ofDays(29), 1));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, 0));
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, 21));
        discord.bot.permissions.remove(Permission.MESSAGE_SEND);
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, 1));
        assertTrue(discord.messages.isEmpty());
    }

    @Test
    void aFailedPublicationLeavesNoGiveawayAndActiveOnesAreLimited() throws Exception {
        discord.logChannelFails = true;
        for (int i = 0; i < GiveawayService.MAX_ACTIVE; i++) {
            assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, 1));
        }
        discord.logChannelFails = false;
        for (int i = 0; i < GiveawayService.MAX_ACTIVE; i++) giveaway(1);
        assertRefused(() -> service.create(staff.proxy, discord.logChannel(), "Nitro", HOUR, 1));
    }

    // ---- Iscrizioni ----

    @Test
    void repeatedAndConcurrentClicksCountOnce() throws Exception {
        long id = giveaway(1);
        List<Callable<Entry>> clicks = new ArrayList<>();
        for (int i = 0; i < 12; i++) clicks.add(() -> service.join(FakeDiscord.GUILD_ID, "3", id));
        var pool = Executors.newFixedThreadPool(6);
        int joined = 0;
        try {
            for (var click : pool.invokeAll(clicks)) if (click.get() == Entry.JOINED) joined++;
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, joined);
        assertEquals(List.of("3"), dao.getEntries(id));
        assertEquals(Entry.ALREADY_JOINED, service.join(FakeDiscord.GUILD_ID, "3", id));

        assertTrue(service.leave(FakeDiscord.GUILD_ID, "3", id));
        assertFalse(service.leave(FakeDiscord.GUILD_ID, "3", id));
        assertEquals(Entry.JOINED, service.join(FakeDiscord.GUILD_ID, "3", id));
    }

    @Test
    void entriesAreClosedAtTheDeadlineAndForOtherServers() throws Exception {
        long id = giveaway(1, "3");
        assertEquals(Entry.CLOSED, service.join("999", "5", id));
        assertEquals(Entry.CLOSED, service.join(FakeDiscord.GUILD_ID, "5", 12345));
        dao.expire(id);
        assertEquals(Entry.CLOSED, service.join(FakeDiscord.GUILD_ID, "5", id));
        assertFalse(service.leave(FakeDiscord.GUILD_ID, "3", id));
        assertEquals(List.of("3"), dao.getEntries(id));
    }

    @Test
    void theCounterIsUpdatedOnceForManyEntries() throws Exception {
        long id = giveaway(1, "10", "11", "12");
        assertTrue(discord.edits.isEmpty());
        check();
        check();
        assertEquals(1, discord.edits.size());
        assertTrue(fields(discord.edits.get(0)).contains("Partecipanti: 3"));
        assertFalse(dao.find(FakeDiscord.GUILD_ID, id).orElseThrow().ended());
    }

    // ---- Estrazione ----

    @Test
    void anExpiredGiveawayIsDrawnAndAnnouncedOnceMentioningOnlyTheWinners() throws Exception {
        long id = giveaway(2, "10", "11", "12", "13");
        dao.expire(id);
        check();
        check();

        assertEquals(1, discord.messages.size());
        MessageCreateData result = discord.messages.get(0);
        List<String> winners = dao.winners(id);
        assertEquals(2, new HashSet<>(winners).size());
        assertTrue(Set.of("10", "11", "12", "13").containsAll(winners));
        assertEquals(new HashSet<>(winners), result.getMentionedUsers());
        assertTrue(result.getAllowedMentions().isEmpty());
        MessageEditData edit = discord.edits.get(discord.edits.size() - 1);
        assertTrue(edit.getComponents().get(0).getButtons().get(0).isDisabled());
    }

    @Test
    void peopleWhoLeftTheServerCannotWin() throws Exception {
        long id = giveaway(3, "10", "11", "12");
        discord.members.remove("10");
        discord.members.remove("12");
        dao.expire(id);
        check();
        assertEquals(List.of("11"), dao.winners(id));
    }

    @Test
    void withoutParticipantsNobodyIsMentioned() throws Exception {
        long id = giveaway(1);
        dao.expire(id);
        check();
        assertEquals("", discord.messages.get(0).getContent());
        assertTrue(dao.winners(id).isEmpty());
        assertTrue(dao.find(FakeDiscord.GUILD_ID, id).orElseThrow().announced());
    }

    @Test
    void endAndTheDeadlineTogetherDrawOnlyOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            long id = giveaway(1, "10", "11", "12");
            var pool = Executors.newFixedThreadPool(4);
            try {
                pool.invokeAll(List.<Callable<Object>>of(
                        () -> endQuietly(id), () -> endQuietly(id),
                        () -> { check(); return null; }, () -> { check(); return null; }));
            } finally {
                pool.shutdownNow();
            }
            check();
            assertEquals(1, dao.winners(id).size());
            assertEquals(1, discord.messages.size());
        }
    }

    private Object endQuietly(long id) throws Exception {
        try {
            return service.end(staff.proxy, id);
        } catch (ConfigurationException alreadyClosing) {
            return null;
        }
    }

    @Test
    void endClosesImmediatelyAndOnlyOnce() throws Exception {
        long id = giveaway(1, "10");
        var result = service.end(staff.proxy, id);
        assertEquals(List.of("10"), result.winners());
        assertEquals(null, result.problem());
        assertRefused(() -> service.end(staff.proxy, id));
        assertRefused(() -> service.end(staff.proxy, 12345));
        assertEquals(1, discord.messages.size());
    }

    // ---- Riavvio ed errori ----

    @Test
    void afterARestartExpiredGiveawaysAndMissingAnnouncementsAreCompleted() throws Exception {
        long expired = giveaway(1, "10");
        long drawn = giveaway(1, "11");
        dao.expire(expired);
        dao.expire(drawn);
        assertTrue(dao.close(drawn, List.of("11")));
        assertFalse(dao.close(drawn, List.of("10")));

        service = new GiveawayService(new GiveawayDAO(database.getDataSource()));
        check();
        assertEquals(2, discord.messages.size());
        assertEquals(List.of("10"), dao.winners(expired));
        assertEquals(List.of("11"), dao.winners(drawn));
    }

    @Test
    void startingTheBotChecksImmediately() throws Exception {
        long id = giveaway(1, "10");
        dao.expire(id);
        service.start(FakeDiscord.stub(JDA.class, Map.of("getGuildById", args -> discord.guild)));
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!dao.find(FakeDiscord.GUILD_ID, id).orElseThrow().announced() && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(1, discord.messages.size());
        assertEquals(List.of("10"), dao.winners(id));
    }

    @Test
    void aTemporaryFailureIsRetriedWithTheSameWinners() throws Exception {
        long id = giveaway(1, "10", "11", "12");
        dao.expire(id);
        discord.sendFailure = FakeDiscord.connectionLost();
        check();
        List<String> winners = dao.winners(id);
        assertEquals(1, winners.size());
        assertFalse(dao.find(FakeDiscord.GUILD_ID, id).orElseThrow().announced());

        discord.sendFailure = null;
        check();
        assertEquals(winners, dao.winners(id));
        assertEquals(1, discord.messages.size());
    }

    @Test
    void aMissingPermissionKeepsTheWinnersAndIsExplained() throws Exception {
        long id = giveaway(1, "10");
        discord.bot.permissions.remove(Permission.MESSAGE_SEND);
        var result = service.end(staff.proxy, id);
        assertEquals(List.of("10"), result.winners());
        assertTrue(result.problem().contains("Invia messaggi"), result.problem());
        discord.bot.permissions.add(Permission.MESSAGE_SEND);
        check();
        assertTrue(discord.messages.isEmpty());
    }

    // ---- Reroll ----

    @Test
    void rerollAddsNewWinnersWithoutRepeatingAnyone() throws Exception {
        long id = giveaway(1, "10", "11", "12");
        assertRefused(() -> service.reroll(staff.proxy, id, 1));
        String first = service.end(staff.proxy, id).winners().get(0);
        discord.messages.clear();

        List<String> second = service.reroll(staff.proxy, id, 1).winners();
        assertFalse(second.contains(first));
        assertEquals(Set.copyOf(second), discord.messages.get(0).getMentionedUsers());

        assertEquals(1, service.reroll(staff.proxy, id, 5).winners().size());
        assertEquals(Set.of("10", "11", "12"), Set.copyOf(dao.winners(id)));
        assertRefused(() -> service.reroll(staff.proxy, id, 1));
        assertRefused(() -> service.reroll(staff.proxy, id, 21));
    }

    private static String fields(MessageEditData data) {
        StringBuilder text = new StringBuilder();
        data.getEmbeds().get(0).getFields().forEach(field ->
                text.append(field.getName()).append(": ").append(field.getValue()).append('\n'));
        return text.toString();
    }

    private static void assertRefused(org.junit.jupiter.api.function.Executable action) {
        assertThrows(ConfigurationException.class, action);
    }
}
