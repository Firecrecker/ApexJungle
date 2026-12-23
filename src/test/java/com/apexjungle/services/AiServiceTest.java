package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.AiSettingsDAO;
import com.apexjungle.services.FakeDiscord.FakeMember;
import com.sun.net.httpserver.HttpServer;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.RestAction;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiServiceTest {

    @TempDir
    Path tempDirectory;

    /** Richieste arrivate al finto servizio di IA. */
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<String> authorizations = new CopyOnWriteArrayList<>();
    private final List<String> replies = new ArrayList<>();
    private final List<String> ticketChannels = new ArrayList<>();
    private int status = 200;
    private String answer = "Ciao!";
    private HttpServer server;
    private Database database;
    private AiSettingsDAO dao;
    private AiService service;
    private FakeDiscord discord;
    private FakeMember admin;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = ("{\"choices\":[{\"message\":{\"content\":\"" + answer + "\"}}]}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        database = new Database(tempDirectory.resolve("ai.db").toString());
        dao = new AiSettingsDAO(database.getDataSource());
        service = service("chiave");
        discord = new FakeDiscord();
        admin = discord.member("4", 10, Permission.ADMINISTRATOR);
        service.setEnabled(admin.proxy, true);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        database.close();
    }

    private AiService service(String key) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/";
        return new AiService(dao, new AiClient(url, key, "openai/gpt-oss-120b"),
                channel -> ticketChannels.contains(channel.getId()), Runnable::run);
    }

    private TextChannel channel(String id) {
        return FakeDiscord.stub(TextChannel.class, Map.of("getId", args -> id, "getGuild", args -> discord.guild,
                "canTalk", args -> true,
                "sendTyping", args -> FakeDiscord.stub(RestAction.class, Map.of("queue", ignored -> null))));
    }

    private void say(User author, String text) { say(author, text, "600", null); }

    private void say(User author, String text, String channelId, Message referenced) {
        Map<String, Function<Object[], Object>> methods = new HashMap<>();
        methods.put("getId", args -> "77");
        methods.put("getAuthor", args -> author);
        methods.put("isWebhookMessage", args -> false);
        methods.put("getContentRaw", args -> text);
        methods.put("getReferencedMessage", args -> referenced);
        methods.put("reply", args -> replyAction(String.valueOf(args[0])));
        service.messageReceived(channel(channelId), FakeDiscord.stub(Message.class, methods));
    }

    /** Registra la risposta solo se le menzioni sono state disattivate. */
    private Object replyAction(String text) {
        boolean[] silent = new boolean[2];
        Object[] self = new Object[1];
        self[0] = FakeDiscord.stub(MessageCreateAction.class, Map.of(
                "setAllowedMentions", args -> { silent[0] = ((Collection<?>) args[0]).isEmpty(); return self[0]; },
                "mentionRepliedUser", args -> { silent[1] = !(boolean) args[0]; return self[0]; },
                "queue", args -> {
                    assertTrue(silent[0] && silent[1], "menzioni non disattivate");
                    replies.add(text);
                    return null;
                }));
        return self[0];
    }

    @Test
    void itAnswersOnlyWhenTagged() {
        User user = FakeDiscord.user("3");
        say(user, "ciao a tutti");
        say(user, "@everyone <@2> <@&1>");
        assertTrue(requests.isEmpty());

        say(user, "<@1> come va?");
        assertEquals(List.of("Ciao!"), replies);
        assertEquals("Bearer chiave", authorizations.get(0));
        assertTrue(requests.get(0).contains("come va?"));
        assertFalse(requests.get(0).contains("<@1>"));
        assertFalse(requests.get(0).contains("utente-3"));
    }

    @Test
    void botsTicketsAndDisabledServersAreIgnored() throws Exception {
        say(FakeDiscord.user("3", true), "<@1> ciao");
        ticketChannels.add("600");
        say(FakeDiscord.user("3"), "<@1> ciao");
        ticketChannels.clear();
        service.setEnabled(admin.proxy, false);
        say(FakeDiscord.user("3"), "<@1> ciao");
        assertTrue(requests.isEmpty());
        assertTrue(replies.isEmpty());
    }

    @Test
    void itCanBeLimitedToOneChannel() throws Exception {
        service.setChannel(admin.proxy, channel("600"));
        say(FakeDiscord.user("3"), "<@1> ciao", "601", null);
        assertTrue(requests.isEmpty());
        say(FakeDiscord.user("3"), "<@1> ciao");
        assertEquals(1, requests.size());
        service.setChannel(admin.proxy, null);
        say(FakeDiscord.user("5"), "<@1> ciao", "601", null);
        assertEquals(2, requests.size());
    }

    @Test
    void theRepliedMessageIsIncluded() {
        say(FakeDiscord.user("3"), "<@1> traduci", "600",
                FakeDiscord.message("5", FakeDiscord.user("9"), "good morning", null));
        assertTrue(requests.get(0).contains("good morning"));
    }

    @Test
    void theCooldownWarnsOnceAndIsPerUser() {
        for (int i = 0; i < 4; i++) say(FakeDiscord.user("3"), "<@1> ciao");
        assertEquals(1, requests.size());
        assertEquals(2, replies.size());
        say(FakeDiscord.user("5"), "<@1> ciao");
        assertEquals(2, requests.size());
    }

    @Test
    void theDailyLimitSurvivesARestart() throws Exception {
        service.setDailyLimit(admin.proxy, 1);
        say(FakeDiscord.user("3"), "<@1> ciao");
        service = service("chiave");
        say(FakeDiscord.user("5"), "<@1> ciao");
        assertEquals(1, requests.size());
        assertTrue(replies.get(1).contains("limite"), replies.get(1));
        assertEquals(1, service.settings(admin.proxy).usedToday());
    }

    @Test
    void failuresAreExplainedAndDoNotUseTheLimit() throws Exception {
        for (int code : new int[]{429, 401, 500}) {
            status = code;
            say(FakeDiscord.user("1" + code), "<@1> ciao");
        }
        status = 200;
        answer = "";
        say(FakeDiscord.user("8"), "<@1> ciao");
        assertEquals(4, replies.size());
        assertTrue(replies.stream().allMatch(reply -> reply.startsWith("❌")));
        assertEquals(0, service.settings(admin.proxy).usedToday());
    }

    @Test
    void aBusyQueueIsReported() throws Exception {
        service = new AiService(dao, new AiClient("http://127.0.0.1:1/", "chiave", "m"), channel -> false,
                task -> { throw new RejectedExecutionException(); });
        say(FakeDiscord.user("3"), "<@1> ciao");
        assertTrue(replies.get(0).startsWith("❌"));
        assertEquals(0, service.settings(admin.proxy).usedToday());
    }

    @Test
    void longTextsAreShortened() {
        answer = "a".repeat(5000);
        say(FakeDiscord.user("3"), "<@1> " + "b".repeat(4000));
        assertEquals(Message.MAX_CONTENT_LENGTH, replies.get(0).length());
        assertFalse(requests.get(0).contains("b".repeat(2001)));
    }

    @Test
    void onlyAdministratorsConfigureAndAKeyIsRequired() {
        FakeMember plain = discord.member("9", 40, Permission.MANAGE_SERVER);
        assertThrows(ConfigurationException.class, () -> service.setEnabled(plain.proxy, true));
        assertThrows(ConfigurationException.class, () -> service.setChannel(plain.proxy, null));
        assertThrows(ConfigurationException.class, () -> service.setDailyLimit(plain.proxy, 5));
        assertThrows(ConfigurationException.class, () -> service.settings(plain.proxy));
        assertThrows(ConfigurationException.class, () -> service.setDailyLimit(admin.proxy, 0));
        assertThrows(ConfigurationException.class, () -> service("").setEnabled(admin.proxy, true));
    }
}
