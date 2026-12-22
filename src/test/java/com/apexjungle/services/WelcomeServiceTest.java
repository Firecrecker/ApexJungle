package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.model.WelcomeFeature;
import com.apexjungle.panels.PanelService;
import com.apexjungle.services.FakeDiscord.FakeMember;
import com.apexjungle.services.FakeDiscord.FakeRole;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Message.MentionType;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WelcomeServiceTest {

    @TempDir
    Path tempDirectory;

    private Database database;
    private GuildDAO guilds;
    private WelcomeService service;
    private FakeDiscord discord;
    private FakeMember admin;
    private FakeMember newcomer;
    private FakeRole role;

    @BeforeEach
    void setUp() throws Exception {
        database = new Database(tempDirectory.resolve("welcome.db").toString());
        guilds = new GuildDAO(database.getDataSource());
        service = new WelcomeService(guilds, new PanelService());
        discord = new FakeDiscord();
        discord.bot.permissions.addAll(List.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_EMBED_LINKS, Permission.MANAGE_ROLES));
        admin = discord.member("4", 30, Permission.ADMINISTRATOR);
        newcomer = discord.member("3", 0);
        role = discord.role("70", 5, Permission.MESSAGE_SEND);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private MessageCreateData onlyMessage() {
        assertEquals(1, discord.messages.size());
        return discord.messages.remove(0);
    }

    // ---- Messaggi ----

    @Test
    void welcomeFillsPlaceholdersAndCanOnlyNotifyTheNewMember() throws Exception {
        service.setChannel(admin.proxy, WelcomeFeature.WELCOME, discord.logChannel());
        service.setMessage(admin.proxy, WelcomeFeature.WELCOME,
                "Ciao {user} in {server}, siamo {membercount}! @everyone {altro}");
        service.memberJoined(newcomer.proxy);

        MessageCreateData message = onlyMessage();
        assertEquals("<@3>", message.getContent());
        assertEquals(Set.of("3"), message.getMentionedUsers());
        assertTrue(message.getAllowedMentions().isEmpty());
        assertTrue(message.getMentionedRoles().isEmpty());
        MessageEmbed embed = message.getEmbeds().get(0);
        assertEquals("Ciao <@3> in Giungla, siamo 42! @everyone {altro}", embed.getDescription());
        assertTrue(embed.getTimestamp() != null && embed.getColor() != null && embed.getFooter() != null);
    }

    @Test
    void goodbyeUsesTheNameWithoutNotifyingAnyone() throws Exception {
        service.setChannel(admin.proxy, WelcomeFeature.GOODBYE, discord.logChannel());
        service.setMessage(admin.proxy, WelcomeFeature.GOODBYE, "{user} è uscito");
        service.memberLeft(discord.guild, FakeDiscord.user("3", false, "__leo__"));

        MessageCreateData message = onlyMessage();
        assertEquals("", message.getContent());
        assertTrue(message.getMentionedUsers().isEmpty());
        assertFalse(message.getAllowedMentions().contains(MentionType.EVERYONE));
        assertEquals("\\_\\_leo\\_\\_ è uscito", message.getEmbeds().get(0).getDescription());
    }

    @Test
    void aDefaultMessageIsUsedUntilOneIsWrittenAndABlankOneRestoresIt() throws Exception {
        service.setChannel(admin.proxy, WelcomeFeature.WELCOME, discord.logChannel());
        service.memberJoined(newcomer.proxy);
        String standard = onlyMessage().getEmbeds().get(0).getDescription();
        assertTrue(standard.contains("<@3>") && standard.contains("Giungla"), standard);

        service.setMessage(admin.proxy, WelcomeFeature.WELCOME, "Altro");
        service.setMessage(admin.proxy, WelcomeFeature.WELCOME, "  \n ");
        service.memberJoined(newcomer.proxy);
        assertEquals(standard, onlyMessage().getEmbeds().get(0).getDescription());
    }

    @Test
    void repeatedPlaceholdersCannotExceedTheEmbedLimit() throws Exception {
        discord.guildName = "g".repeat(100);
        service.setChannel(admin.proxy, WelcomeFeature.WELCOME, discord.logChannel());
        service.setMessage(admin.proxy, WelcomeFeature.WELCOME, "{server}".repeat(150));
        service.memberJoined(newcomer.proxy);
        assertTrue(onlyMessage().getEmbeds().get(0).getDescription().length()
                <= MessageEmbed.DESCRIPTION_MAX_LENGTH);
    }

    @Test
    void invalidMessagesAreRefused() {
        assertThrows(ConfigurationException.class, () -> service.setMessage(admin.proxy, WelcomeFeature.WELCOME,
                "x".repeat(WelcomeService.MAX_MESSAGE_LENGTH + 1)));
        assertThrows(ConfigurationException.class,
                () -> service.setMessage(admin.proxy, WelcomeFeature.AUTOROLE, "testo"));
    }

    @Test
    void botsAreIgnored() throws Exception {
        enableEverything();
        newcomer.user = FakeDiscord.user("3", true);
        service.memberJoined(newcomer.proxy);
        service.memberAccepted(newcomer.proxy);
        service.memberLeft(discord.guild, newcomer.user);
        assertTrue(discord.messages.isEmpty());
        assertTrue(discord.requests.isEmpty());
    }

    // ---- Attivazione ----

    @Test
    void nothingHappensUntilAFeatureIsConfigured() throws Exception {
        service.memberJoined(newcomer.proxy);
        service.memberLeft(discord.guild, newcomer.user);
        guilds.setWelcomeChannel(FakeDiscord.GUILD_ID, FakeDiscord.LOG_CHANNEL_ID);
        guilds.setAutoroleId(FakeDiscord.GUILD_ID, "70");
        service.memberJoined(newcomer.proxy);
        assertTrue(discord.messages.isEmpty());
        assertTrue(discord.requests.isEmpty());
        assertThrows(ConfigurationException.class,
                () -> service.activate(admin.proxy, WelcomeFeature.GOODBYE));
    }

    @Test
    void eachFeatureIsSwitchedOffWithoutLosingItsSettings() throws Exception {
        enableEverything();
        service.deactivate(admin.proxy, WelcomeFeature.WELCOME);
        service.memberJoined(newcomer.proxy);
        assertTrue(discord.messages.isEmpty());
        assertEquals(List.of("role 3 70"), discord.requests);

        service.activate(admin.proxy, WelcomeFeature.WELCOME);
        service.memberJoined(newcomer.proxy);
        onlyMessage();

        discord.requests.clear();
        service.deactivate(admin.proxy, null);
        service.memberJoined(newcomer.proxy);
        service.memberLeft(discord.guild, newcomer.user);
        assertTrue(discord.messages.isEmpty());
        assertTrue(discord.requests.isEmpty());
        assertEquals("70", service.settings(admin.proxy).autoroleId());
    }

    @Test
    void onlyAdministratorsCanConfigure() throws Exception {
        FakeMember plain = discord.member("9", 40, Permission.MANAGE_SERVER, Permission.MANAGE_ROLES);
        assertThrows(ConfigurationException.class,
                () -> service.setChannel(plain.proxy, WelcomeFeature.WELCOME, discord.logChannel()));
        assertThrows(ConfigurationException.class, () -> service.setRole(plain.proxy, role.proxy));
        assertThrows(ConfigurationException.class,
                () -> service.setMessage(plain.proxy, WelcomeFeature.WELCOME, "ciao"));
        assertThrows(ConfigurationException.class, () -> service.activate(plain.proxy, WelcomeFeature.WELCOME));
        assertThrows(ConfigurationException.class, () -> service.deactivate(plain.proxy, null));
        assertThrows(ConfigurationException.class, () -> service.settings(plain.proxy));
        assertThrows(ConfigurationException.class, () -> service.problems(plain.proxy));
    }

    @Test
    void theChannelMustBeWritable() throws Exception {
        discord.bot.permissions.remove(Permission.MESSAGE_SEND);
        assertThrows(ConfigurationException.class,
                () -> service.setChannel(admin.proxy, WelcomeFeature.WELCOME, discord.logChannel()));
        assertNull(service.settings(admin.proxy).welcomeChannel());
    }

    // ---- Autorole ----

    @Test
    void theRoleIsGivenAfterTheRulesAreAccepted() throws Exception {
        enableEverything();
        newcomer.pending = true;
        service.memberJoined(newcomer.proxy);
        onlyMessage();
        assertTrue(discord.requests.isEmpty());

        service.memberAccepted(newcomer.proxy);
        assertTrue(discord.requests.isEmpty());

        newcomer.pending = false;
        service.memberAccepted(newcomer.proxy);
        assertEquals(List.of("role 3 70"), discord.requests);
        assertTrue(discord.messages.isEmpty());
    }

    @Test
    void unsafeOrUnmanageableRolesAreRefused() throws Exception {
        FakeRole moderator = discord.role("71", 5, Permission.KICK_MEMBERS);
        FakeRole aboveBot = discord.role("72", 50);
        FakeRole sameAsAdmin = discord.role("73", 30);
        FakeRole managed = discord.role("74", 5);
        managed.managed = true;
        for (FakeRole refused : List.of(moderator, aboveBot, sameAsAdmin, managed)) {
            assertThrows(ConfigurationException.class, () -> service.setRole(admin.proxy, refused.proxy));
        }
        discord.bot.permissions.remove(Permission.MANAGE_ROLES);
        assertThrows(ConfigurationException.class, () -> service.setRole(admin.proxy, role.proxy));
        assertNull(service.settings(admin.proxy).autoroleId());
    }

    @Test
    void aRoleThatBecameDangerousIsNoLongerGiven() throws Exception {
        enableEverything();
        role.permissions.add(Permission.BAN_MEMBERS);
        service.memberJoined(newcomer.proxy);
        onlyMessage();
        assertTrue(discord.requests.isEmpty());
        assertTrue(String.join("\n", service.problems(admin.proxy)).contains("moderazione"));
    }

    @Test
    void aFailureInOneFeatureDoesNotStopTheOther() throws Exception {
        enableEverything();
        discord.nextFailure = FakeDiscord.connectionLost();
        service.memberJoined(newcomer.proxy);
        onlyMessage();

        discord.nextFailure = null;
        discord.logChannelFails = true;
        service.memberJoined(newcomer.proxy);
        assertEquals(List.of("role 3 70"), discord.requests);
    }

    // ---- Verifica ----

    @Test
    void theTestShowsPreviewsAndProblemsWithoutSideEffects() throws Exception {
        enableEverything();
        assertTrue(service.problems(admin.proxy).isEmpty());
        assertTrue(service.preview(admin.proxy, WelcomeFeature.WELCOME).build().getDescription().contains("<@4>"));
        assertTrue(service.preview(admin.proxy, WelcomeFeature.GOODBYE).build().getDescription()
                .contains("utente-4"));

        discord.roles.clear();
        discord.bot.permissions.remove(Permission.MESSAGE_SEND);
        String problems = String.join("\n", service.problems(admin.proxy));
        assertTrue(problems.contains("Invia messaggi") && problems.contains("ruolo"), problems);
        assertTrue(discord.messages.isEmpty());
        assertTrue(discord.requests.isEmpty());
    }

    private void enableEverything() throws Exception {
        service.setChannel(admin.proxy, WelcomeFeature.WELCOME, discord.logChannel());
        service.setChannel(admin.proxy, WelcomeFeature.GOODBYE, discord.logChannel());
        service.setRole(admin.proxy, role.proxy);
    }
}
