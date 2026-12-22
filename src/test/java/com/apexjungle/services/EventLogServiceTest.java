package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.EventLogDAO;
import com.apexjungle.database.model.LogEventType;
import com.apexjungle.services.FakeDiscord.FakeMember;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogChange;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventLogServiceTest {

    @TempDir
    Path tempDirectory;

    private final Set<String> ticketChannels = new HashSet<>();
    private final User author = FakeDiscord.user("3");
    private Database database;
    private MessageCache messages;
    private EventLogService service;
    private FakeDiscord discord;
    private FakeMember admin;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(tempDirectory.resolve("events.db").toString());
        messages = new MessageCache();
        service = new EventLogService(new EventLogDAO(database.getDataSource()), messages,
                channel -> ticketChannels.contains(channel.getId()));
        discord = new FakeDiscord();
        discord.bot.permissions.addAll(List.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_EMBED_LINKS, Permission.VIEW_AUDIT_LOGS));
        admin = discord.member("4", 10, Permission.ADMINISTRATOR);
        discord.member("3", 5);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private void enable(boolean content) throws Exception {
        service.setChannel(admin.proxy, discord.logChannel());
        service.setContentIncluded(admin.proxy, content);
    }

    private String onlyLog() {
        assertEquals(1, discord.logEmbeds.size());
        MessageEmbed embed = discord.logEmbeds.remove(0);
        assertEquals("ApexJungle • Log eventi", embed.getFooter().getText());
        assertTrue(embed.getTimestamp() != null && embed.getColor() != null);
        return embed.getTitle() + "\n" + embed.getDescription() + "\n" + embed.getFields().stream()
                .map(field -> field.getName() + ": " + field.getValue()).collect(Collectors.joining("\n"));
    }

    private void assertNoLog() {
        assertTrue(discord.logEmbeds.isEmpty(), () -> discord.logEmbeds.get(0).getTitle());
    }

    private static void assertContains(String text, String... parts) {
        for (String part : parts) assertTrue(text.contains(part), "Manca '" + part + "' in:\n" + text);
    }

    // ---- Messaggi ----

    @Test
    void nothingIsLoggedOrRememberedWithoutAChannel() {
        service.remember(discord.channel, FakeDiscord.message("11", author, "ciao", null));
        service.messageDeleted(discord.channel, "11");
        service.memberJoined(discord.members.get("3").proxy);
        assertNoLog();
        assertEquals(0, messages.size());
    }

    @Test
    void deletedMessageShowsTextAndAttachmentsWhenAllowed() throws Exception {
        enable(true);
        service.remember(discord.channel, FakeDiscord.message("11", author, "testo segreto", null, "foto.png"));
        service.messageDeleted(discord.channel, "11");
        assertContains(onlyLog(), "Messaggio eliminato", "testo segreto", "foto.png", "<@3>", "<#600>");
    }

    @Test
    void contentIsNeitherShownNorKeptWhenNotAllowed() throws Exception {
        enable(false);
        service.remember(discord.channel, FakeDiscord.message("11", author, "testo segreto", null, "foto.png"));
        assertFalse(messages.get("11").toString().contains("segreto"));
        assertFalse(messages.get("11").toString().contains("foto"));
        service.messageDeleted(discord.channel, "11");
        String log = onlyLog();
        assertContains(log, "<@3>", "disattivata");
        assertFalse(log.contains("segreto") || log.contains("foto.png"));
    }

    @Test
    void turningContentOffForgetsWhatWasRemembered() throws Exception {
        enable(true);
        service.remember(discord.channel, FakeDiscord.message("11", author, "testo segreto", null));
        service.setContentIncluded(admin.proxy, false);
        assertEquals(0, messages.size());
        service.remember(discord.channel, FakeDiscord.message("12", author, "altro", null));
        service.setChannel(admin.proxy, null);
        assertEquals(0, messages.size());
    }

    @Test
    void unknownDeletedMessageIsDeclaredUnavailable() throws Exception {
        enable(true);
        service.messageDeleted(discord.channel, "11");
        assertContains(onlyLog(), "non disponibile", "Sconosciuto");
        // Nel canale dei log un messaggio sconosciuto è quasi sempre del bot stesso.
        service.messageDeleted(discord.logChannel(), "12");
        assertNoLog();
    }

    @Test
    void botAndTicketMessagesAreIgnored() throws Exception {
        enable(true);
        User bot = FakeDiscord.user("8", true);
        service.remember(discord.channel, FakeDiscord.message("11", bot, "bot", null));
        service.messageEdited(discord.channel, FakeDiscord.message("11", bot, "bot 2", OffsetDateTime.now()));
        service.messageDeleted(discord.channel, "11");
        assertNoLog();

        service.remember(discord.channel, FakeDiscord.message("12", author, "privato", null));
        ticketChannels.add("600");
        service.messageEdited(discord.channel, FakeDiscord.message("12", author, "privato 2", OffsetDateTime.now()));
        service.messageDeleted(discord.channel, "12");
        service.messagesBulkDeleted(discord.channel, List.of("13", "14"));
        assertNoLog();
    }

    @Test
    void editShowsBeforeAndAfterThenTracksTheNewText() throws Exception {
        enable(true);
        service.remember(discord.channel, FakeDiscord.message("11", author, "prima", null, "a.png", "b.png"));
        service.messageEdited(discord.channel,
                FakeDiscord.message("11", author, "dopo", OffsetDateTime.now(), "b.png"));
        String log = onlyLog();
        assertContains(log, "Messaggio modificato", "prima", "dopo", "a.png", "https://discord.com/channels/");
        assertFalse(log.contains("b.png"));

        service.messageDeleted(discord.channel, "11");
        assertContains(onlyLog(), "dopo");
    }

    @Test
    void updatesThatDoNotChangeTheMessageAreIgnored() throws Exception {
        for (boolean content : new boolean[]{true, false}) {
            enable(content);
            service.remember(discord.channel, FakeDiscord.message("11", author, "link", null));
            service.messageEdited(discord.channel, FakeDiscord.message("11", author, "link", null));
            // Non in memoria: anteprima di un link (mai modificato) o messaggio fissato (modificato tempo fa).
            service.messageEdited(discord.channel, FakeDiscord.message("12", author, "x", null));
            service.messageEdited(discord.channel,
                    FakeDiscord.message("13", author, "x", OffsetDateTime.now().minusHours(1)));
            assertNoLog();
        }
    }

    @Test
    void editOfAnUnknownMessageDoesNotInventThePreviousText() throws Exception {
        enable(true);
        service.messageEdited(discord.channel, FakeDiscord.message("11", author, "dopo", OffsetDateTime.now()));
        assertContains(onlyLog(), "non disponibile", "dopo");
    }

    @Test
    void editWithoutContentPermissionIsStillReported() throws Exception {
        enable(false);
        service.remember(discord.channel, FakeDiscord.message("11", author, "prima", null));
        service.messageEdited(discord.channel, FakeDiscord.message("11", author, "dopo", OffsetDateTime.now()));
        String log = onlyLog();
        assertContains(log, "Messaggio modificato", "<@3>");
        assertFalse(log.contains("prima") || log.contains("dopo"));
    }

    @Test
    void bulkDeletionProducesOneSummaryWithoutPurgedOrBotMessages() throws Exception {
        enable(true);
        service.remember(discord.channel, FakeDiscord.message("11", author, "uno", null));
        service.remember(discord.channel, FakeDiscord.message("12", FakeDiscord.user("8", true), "bot", null));
        service.messagesBulkDeleted(discord.channel, List.of("11", "12", "13"));
        String log = onlyLog();
        assertContains(log, "eliminati in blocco", "Messaggi: 2", "uno");
        assertFalse(log.contains("bot"));

        messages.suppressDeletions(List.of("21", "22", "23"));
        service.messagesBulkDeleted(discord.channel, List.of("21", "22"));
        service.messageDeleted(discord.channel, "23");
        assertNoLog();
    }

    @Test
    void longestPossibleMessagesFitInAnEmbed() throws Exception {
        enable(true);
        String text = "x".repeat(4_000);
        String[] files = IntStream.range(0, 10).mapToObj(i -> i + "f".repeat(250)).toArray(String[]::new);
        service.remember(discord.channel, FakeDiscord.message("11", author, text, null, files));
        service.messageEdited(discord.channel, FakeDiscord.message("11", author, text + "y", OffsetDateTime.now()));
        onlyLog();
        service.remember(discord.channel, FakeDiscord.message("12", author, text, null, files));
        service.messageDeleted(discord.channel, "12");
        onlyLog();
        List<String> ids = IntStream.range(100, 200).mapToObj(String::valueOf).toList();
        ids.forEach(id -> service.remember(discord.channel, FakeDiscord.message(id, author, text, null)));
        service.messagesBulkDeleted(discord.channel, ids);
        assertContains(onlyLog(), "Messaggi: 100", "altri");
    }

    // ---- Membri ----

    @Test
    void joinAndLeaveAreLogged() throws Exception {
        enable(false);
        service.memberJoined(discord.members.get("3").proxy);
        assertContains(onlyLog(), "entrato", "<@3>", "42", "Account creato");
        service.memberLeft(discord.guild, author);
        assertContains(onlyLog(), "uscito o rimosso", "<@3>");
    }

    private static AuditLogEntry audit(ActionType type, long actor, Map<String, AuditLogChange> changes) {
        return new AuditLogEntry(type, type.getKey(), 1L, actor, 3L, null, null, null, "motivo", changes, Map.of());
    }

    private static Map<String, AuditLogChange> change(String key, Object before, Object after) {
        return Map.of(key, new AuditLogChange(before, after, key));
    }

    @Test
    void banUnbanAndTimeoutNameTheModerator() throws Exception {
        enable(false);
        service.auditEntry(discord.guild, audit(ActionType.BAN, 2, Map.of()));
        assertContains(onlyLog(), "bannato", "<@3>", "<@2>", "motivo");
        service.auditEntry(discord.guild, audit(ActionType.UNBAN, 2, Map.of()));
        assertContains(onlyLog(), "Ban revocato");
        OffsetDateTime until = OffsetDateTime.now().plusHours(1);
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_UPDATE, 2,
                change("communication_disabled_until", null, until.toString())));
        assertContains(onlyLog(), "Timeout applicato", "<t:" + until.toEpochSecond() + ":f>");
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_UPDATE, 2,
                change("communication_disabled_until", until.toString(), null)));
        assertContains(onlyLog(), "Timeout rimosso");
    }

    @Test
    void nicknameChangeShowsBothNames() throws Exception {
        enable(false);
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_UPDATE, 3, change("nick", null, "Nuovo")));
        assertContains(onlyLog(), "Nickname", "Nessuno", "Nuovo");
    }

    @Test
    void actionsByTheBotAndUnrelatedEntriesAreIgnored() throws Exception {
        enable(false);
        for (LogEventType type : LogEventType.values()) service.setTypeEnabled(admin.proxy, type, true);
        long bot = 1;
        service.auditEntry(discord.guild, audit(ActionType.BAN, bot, Map.of()));
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_UPDATE, bot, change("nick", "a", "b")));
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_ROLE_UPDATE, bot,
                change("$add", null, List.of(Map.of("id", "77", "name", "Colore")))));
        service.auditEntry(discord.guild, audit(ActionType.MEMBER_UPDATE, 2, change("mute", false, true)));
        service.auditEntry(discord.guild, audit(ActionType.CHANNEL_CREATE, 2, Map.of()));
        assertNoLog();
    }

    @Test
    void rolesAndVoiceAreLoggedOnlyWhenEnabled() throws Exception {
        enable(false);
        var roles = audit(ActionType.MEMBER_ROLE_UPDATE, 2, Map.of(
                "$add", new AuditLogChange(null, List.of(Map.of("id", "77", "name", "Vip")), "$add"),
                "$remove", new AuditLogChange(null, List.of(Map.of("id", "78", "name", "Base")), "$remove")));
        var member = discord.members.get("3").proxy;
        VoiceChannel one = FakeDiscord.stub(VoiceChannel.class, Map.of("getId", args -> "701"));
        VoiceChannel two = FakeDiscord.stub(VoiceChannel.class, Map.of("getId", args -> "702"));
        service.auditEntry(discord.guild, roles);
        service.voiceChanged(member, null, one);
        assertNoLog();

        service.setTypeEnabled(admin.proxy, LogEventType.ROLE, true);
        service.setTypeEnabled(admin.proxy, LogEventType.VOICE, true);
        service.auditEntry(discord.guild, roles);
        assertContains(onlyLog(), "<@&77>", "<@&78>");
        service.voiceChanged(member, null, one);
        assertContains(onlyLog(), "Ingresso", "<#701>");
        service.voiceChanged(member, one, two);
        assertContains(onlyLog(), "<#701>", "<#702>");
        service.voiceChanged(member, two, null);
        assertContains(onlyLog(), "Uscita", "<#702>");
    }

    @Test
    void disabledTypesAreNotLogged() throws Exception {
        enable(false);
        service.setTypeEnabled(admin.proxy, LogEventType.MEMBER_JOIN, false);
        service.memberJoined(discord.members.get("3").proxy);
        assertNoLog();
        service.memberLeft(discord.guild, author);
        onlyLog();
    }

    // ---- Resilienza e configurazione ----

    @Test
    void discordProblemsNeverReachTheListener() throws Exception {
        enable(false);
        discord.logChannelFails = true;
        service.memberLeft(discord.guild, author);
        discord.logChannelFails = false;
        discord.bot.permissions.remove(Permission.MESSAGE_SEND);
        service.memberLeft(discord.guild, author);
        assertNoLog();
        discord.bot.permissions.add(Permission.MESSAGE_SEND);
        service.memberLeft(discord.guild, author);
        onlyLog();
    }

    @Test
    void aFloodOfEventsCannotFillTheQueueWithoutLimit() throws Exception {
        enable(false);
        discord.logChannelStalls = true;
        for (int i = 0; i < EventLogService.MAX_PENDING + 50; i++) service.memberLeft(discord.guild, author);
        assertEquals(EventLogService.MAX_PENDING, service.pending(FakeDiscord.GUILD_ID));
    }

    @Test
    void failedSendsFreeTheirPlaceInTheQueue() throws Exception {
        enable(false);
        discord.logChannelFails = true;
        for (int i = 0; i < 5; i++) service.memberLeft(discord.guild, author);
        assertEquals(0, service.pending(FakeDiscord.GUILD_ID));
    }

    @Test
    void onlyAdministratorsCanConfigureAndTheChannelMustBeWritable() throws Exception {
        FakeMember plain = discord.member("9", 40, Permission.MANAGE_SERVER);
        assertThrows(ConfigurationException.class, () -> service.setChannel(plain.proxy, discord.logChannel()));
        assertThrows(ConfigurationException.class, () -> service.setContentIncluded(plain.proxy, true));
        assertThrows(ConfigurationException.class,
                () -> service.setTypeEnabled(plain.proxy, LogEventType.VOICE, true));
        assertThrows(ConfigurationException.class, () -> service.settings(plain.proxy));

        discord.bot.permissions.remove(Permission.MESSAGE_EMBED_LINKS);
        assertThrows(ConfigurationException.class, () -> service.setChannel(admin.proxy, discord.logChannel()));
        assertEquals(null, service.settings(admin.proxy).channelId());
    }

    @Test
    void configurationProblemsAreExplained() throws Exception {
        enable(false);
        assertTrue(service.problems(admin.proxy).isEmpty());
        discord.bot.permissions.removeAll(List.of(Permission.VIEW_AUDIT_LOGS, Permission.MESSAGE_SEND));
        assertContains(String.join("\n", service.problems(admin.proxy)),
                "Visualizza registro attività", "Invia messaggi");
    }
}
