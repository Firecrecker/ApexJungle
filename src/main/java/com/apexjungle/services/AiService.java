package com.apexjungle.services;

import com.apexjungle.database.dao.AiSettingsDAO;
import com.apexjungle.database.model.AiSettings;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/** Risponde con l'IA solo ai messaggi che menzionano il bot. Le conversazioni non vengono salvate. */
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    public static final int MAX_DAILY_LIMIT = 1_000;
    private static final int MAX_INPUT_LENGTH = 2_000;
    private static final int WORKERS = 2;
    private static final int MAX_WAITING = 20;

    private static final String INSTRUCTIONS = """
            Sei ApexJungle, l'assistente di un server Discord. Rispondi nella lingua dell'utente, \
            in modo cordiale e breve: al massimo 1500 caratteri. Non conosci le regole, lo staff né gli \
            eventi del server: se te li chiedono, dillo e invita a rivolgersi allo staff o ad aprire un \
            ticket. Non puoi eseguire comandi né azioni di moderazione, e non devi fingere di averlo fatto. \
            Se non sai qualcosa, dillo.""";

    private final AiSettingsDAO settingsDAO;
    private final AiClient client;
    private final Predicate<GuildMessageChannel> excludedChannel;
    private final Executor executor;
    /** Messaggi recenti per server e utente: il primo riceve risposta, il secondo un avviso, gli altri nulla. */
    private final Cache<String, AtomicInteger> recentRequests = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(15)).maximumSize(10_000).build();

    public AiService(AiSettingsDAO settingsDAO, AiClient client, Predicate<GuildMessageChannel> excludedChannel) {
        this(settingsDAO, client, excludedChannel, createExecutor());
    }

    AiService(AiSettingsDAO settingsDAO, AiClient client, Predicate<GuildMessageChannel> excludedChannel,
              Executor executor) {
        this.settingsDAO = settingsDAO;
        this.client = client;
        this.excludedChannel = excludedChannel;
        this.executor = executor;
    }

    /** Thread separati: una risposta lenta non deve occupare quelli degli eventi. */
    private static Executor createExecutor() {
        return new ThreadPoolExecutor(WORKERS, WORKERS, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(MAX_WAITING), task -> {
            Thread thread = new Thread(task, "ApexJungle-ai");
            thread.setDaemon(true);
            return thread;
        });
    }

    // ---- Messaggi ----

    public void messageReceived(GuildMessageChannel channel, Message message) {
        if (message.getAuthor().isBot() || message.isWebhookMessage()) return;
        Guild guild = channel.getGuild();
        // Il tag deve essere nel testo: @everyone, ruoli e risposte non bastano.
        String tag = "<@!?" + guild.getSelfMember().getId() + ">";
        String content = message.getContentRaw();
        String question = content.replaceAll(tag, "").strip();
        if (question.length() == content.strip().length()) return;

        String guildId = guild.getId();
        try {
            AiSettings settings = settingsDAO.load(guildId);
            if (!settings.enabled() || !client.isConfigured() || !channel.canTalk()) return;
            if (settings.channelId() != null && !settings.channelId().equals(channel.getId())) return;
            if (excludedChannel.test(channel)) return;

            int recent = recentRequests.get(guildId + ":" + message.getAuthor().getId(),
                    key -> new AtomicInteger()).incrementAndGet();
            if (recent > 1) {
                if (recent == 2) reply(message, "⏳ Aspetta qualche secondo prima di scrivermi ancora.");
                return;
            }
            String prompt = promptOf(question, message.getReferencedMessage());
            if (prompt.isEmpty()) {
                reply(message, "Ciao! Scrivi la tua domanda insieme al tag.");
                return;
            }
            if (!settingsDAO.reserve(guildId)) {
                reply(message, "⏳ Ho raggiunto il limite di risposte di oggi: riprova domani.");
                return;
            }
            try {
                executor.execute(() -> answer(channel, message, prompt));
            } catch (RejectedExecutionException busy) {
                fail(guildId, message, "Ho troppe richieste in corso: riprova tra poco.");
            }
        } catch (SQLException error) {
            log.error("Impostazioni dell'IA non disponibili per il server {}", guildId, error);
        }
    }

    private static String promptOf(String question, Message referenced) {
        String context = referenced == null ? "" : referenced.getContentRaw().strip();
        if (context.isEmpty()) return shorten(question, MAX_INPUT_LENGTH);
        return "Messaggio a cui l'utente risponde:\n" + shorten(context, MAX_INPUT_LENGTH)
                + "\n\nRichiesta dell'utente:\n" + shorten(question, MAX_INPUT_LENGTH);
    }

    private void answer(GuildMessageChannel channel, Message message, String prompt) {
        String guildId = channel.getGuild().getId();
        try {
            channel.sendTyping().queue(null, error -> log.debug("Indicatore di scrittura non inviato", error));
            reply(message, client.complete(INSTRUCTIONS, prompt));
        } catch (AiClient.HttpStatusException error) {
            log.warn("Risposta IA non riuscita nel server {}: HTTP {}", guildId, error.status);
            fail(guildId, message, switch (error.status) {
                case 429 -> "Il servizio di IA ha raggiunto il suo limite: riprova più tardi.";
                case 401, 403 -> "L'IA non è configurata correttamente: avvisa lo staff.";
                default -> "Il servizio di IA non è disponibile: riprova più tardi.";
            });
        } catch (IOException | RuntimeException error) {
            log.warn("Risposta IA non riuscita nel server {}", guildId, error);
            fail(guildId, message, "Non sono riuscito a rispondere: riprova più tardi.");
        }
    }

    /** Avvisa l'utente senza consumare il limite giornaliero. */
    private void fail(String guildId, Message message, String reason) {
        try {
            settingsDAO.release(guildId);
        } catch (SQLException error) {
            log.warn("Conteggio dell'IA non corretto nel server {}", guildId, error);
        }
        reply(message, "❌ " + reason);
    }

    private static void reply(Message message, String text) {
        message.reply(shorten(text, Message.MAX_CONTENT_LENGTH))
                .setAllowedMentions(Collections.emptySet())
                .mentionRepliedUser(false)
                .queue(null, error -> log.warn("Risposta dell'IA non inviata", error));
    }

    private static String shorten(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
    }

    // ---- Configurazione ----

    public AiSettings settings(Member administrator) throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        return settingsDAO.load(administrator.getGuild().getId());
    }

    public void setEnabled(Member administrator, boolean enabled) throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        if (enabled && !client.isConfigured()) {
            throw new ConfigurationException("Manca la chiave del servizio di IA: chi gestisce il bot deve "
                    + "impostare `AI_API_KEY` nel file `.env` e riavviarlo.");
        }
        settingsDAO.setEnabled(administrator.getGuild().getId(), enabled);
    }

    /** @param channel null per rispondere in tutti i canali */
    public void setChannel(Member administrator, GuildMessageChannel channel)
            throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        if (channel != null && !channel.canTalk()) {
            throw new ConfigurationException("In quel canale il bot non può scrivere.");
        }
        settingsDAO.setChannel(administrator.getGuild().getId(), channel == null ? null : channel.getId());
    }

    public void setDailyLimit(Member administrator, int limit) throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        if (limit < 1 || limit > MAX_DAILY_LIMIT) {
            throw new ConfigurationException("Il limite deve essere compreso tra 1 e " + MAX_DAILY_LIMIT + ".");
        }
        settingsDAO.setDailyLimit(administrator.getGuild().getId(), limit);
    }
}
