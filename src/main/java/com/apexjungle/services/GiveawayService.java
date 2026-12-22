package com.apexjungle.services;

import com.apexjungle.database.dao.GiveawayDAO;
import com.apexjungle.database.model.Giveaway;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.exceptions.ErrorHandler;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.exceptions.PermissionException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import net.dv8tion.jda.api.utils.messages.MessageEditBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Iscrizioni, estrazione e pubblicazione dei giveaway. */
public class GiveawayService {

    private static final Logger log = LoggerFactory.getLogger(GiveawayService.class);

    public static final int MAX_ACTIVE = 20;
    public static final int MAX_WINNERS = 20;
    public static final int MAX_PRIZE_LENGTH = 200;
    private static final Duration MIN_DURATION = Duration.ofMinutes(1);
    private static final int CHECK_SECONDS = 15;

    /** Errori che un nuovo tentativo automatico non risolverebbe. */
    private static final Set<ErrorResponse> PERMANENT_ERRORS = EnumSet.of(ErrorResponse.UNKNOWN_CHANNEL,
            ErrorResponse.MISSING_ACCESS, ErrorResponse.MISSING_PERMISSIONS);

    private final GiveawayDAO giveawayDAO;
    private final SecureRandom random = new SecureRandom();
    /** Giveaway in chiusura o in aggiornamento: il comando e il controllo periodico non si sovrappongono. */
    private final Set<Long> busy = ConcurrentHashMap.newKeySet();
    /** Giveaway con nuovi iscritti e relativo server: il contatore si aggiorna al controllo successivo. */
    private final Map<Long, String> outdatedCounters = new ConcurrentHashMap<>();
    private ScheduledExecutorService scheduler;

    public enum Entry { JOINED, ALREADY_JOINED, CLOSED }

    /** @param problem motivo per cui il risultato non è stato pubblicato, null se è andato a buon fine */
    public record Result(Giveaway giveaway, List<String> winners, String problem) {}

    public GiveawayService(GiveawayDAO giveawayDAO) {
        this.giveawayDAO = giveawayDAO;
    }

    // ---- Controllo periodico ----

    /** Avvia il controllo delle scadenze, che riprende anche i giveaway scaduti a bot spento. */
    public synchronized void start(JDA jda) {
        if (scheduler != null) return;
        scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "ApexJungle-giveaways");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(() -> checkPending(jda::getGuildById), 0, CHECK_SECONDS, TimeUnit.SECONDS);
    }

    public synchronized void stop() {
        if (scheduler == null) return;
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) scheduler.shutdownNow();
        } catch (InterruptedException interrupted) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /** Non lancia eccezioni: un errore fermerebbe i controlli successivi. */
    void checkPending(Function<String, Guild> guilds) {
        try {
            for (Giveaway giveaway : giveawayDAO.listPending()) {
                Guild guild = guilds.apply(giveaway.guildId());
                // Server temporaneamente non disponibile, o bot rimosso.
                if (guild == null) continue;
                try {
                    conclude(guild, giveaway.id());
                } catch (SQLException | RuntimeException error) {
                    log.warn("Giveaway {} non concluso, nuovo tentativo tra {} secondi",
                            giveaway.id(), CHECK_SECONDS, error);
                }
            }
        } catch (SQLException | RuntimeException error) {
            log.error("Controllo dei giveaway non riuscito", error);
        }
        for (Map.Entry<Long, String> outdated : List.copyOf(outdatedCounters.entrySet())) {
            try {
                updateCounter(guilds.apply(outdated.getValue()), outdated.getKey());
            } catch (SQLException | RuntimeException error) {
                log.warn("Contatore del giveaway {} non aggiornato", outdated.getKey(), error);
            }
        }
    }

    private void updateCounter(Guild guild, long id) throws SQLException {
        if (guild == null || !busy.add(id)) return;
        try {
            // Rimosso prima della lettura: un'iscrizione successiva richiede un altro aggiornamento.
            outdatedCounters.remove(id);
            Giveaway giveaway = giveawayDAO.find(guild.getId(), id).orElse(null);
            if (giveaway == null || giveaway.ended()) return;
            edit(guild, giveaway, GiveawayEmbeds.active(giveaway, giveawayDAO.getEntries(id).size()), true);
        } finally {
            busy.remove(id);
        }
    }

    // ---- Iscrizioni ----

    public Entry join(String guildId, String userId, long id) throws SQLException {
        if (giveawayDAO.addEntry(guildId, id, userId)) {
            outdatedCounters.put(id, guildId);
            return Entry.JOINED;
        }
        boolean open = giveawayDAO.find(guildId, id)
                .filter(giveaway -> !giveaway.ended() && giveaway.endAt() > System.currentTimeMillis() / 1000L)
                .isPresent();
        return open ? Entry.ALREADY_JOINED : Entry.CLOSED;
    }

    /** @return false se l'utente non era iscritto o le iscrizioni sono chiuse */
    public boolean leave(String guildId, String userId, long id) throws SQLException {
        boolean removed = giveawayDAO.removeEntry(guildId, id, userId);
        if (removed) outdatedCounters.put(id, guildId);
        return removed;
    }

    // ---- Comandi ----

    public Giveaway create(Member staff, GuildMessageChannel channel, String prize, Duration duration, int winners)
            throws ConfigurationException, SQLException {
        requireManager(staff);
        String cleanPrize = prize == null ? "" : prize.strip();
        if (cleanPrize.isEmpty() || cleanPrize.length() > MAX_PRIZE_LENGTH) {
            throw new ConfigurationException("Il premio deve avere da 1 a " + MAX_PRIZE_LENGTH + " caratteri.");
        }
        if (duration == null || duration.compareTo(MIN_DURATION) < 0 || duration.compareTo(DurationParser.MAX) > 0) {
            throw new ConfigurationException("La durata deve essere compresa tra 1 minuto e 28 giorni.");
        }
        requireWinnerCount(winners);
        Guild guild = staff.getGuild();
        List<String> missing = EventLogService.missingPermissions(guild, channel);
        if (!missing.isEmpty()) {
            throw new ConfigurationException("In quel canale al bot mancano i permessi: "
                    + String.join(", ", missing) + ".");
        }

        long endAt = System.currentTimeMillis() / 1000L + duration.toSeconds();
        long id = giveawayDAO.create(guild.getId(), channel.getId(), staff.getId(), cleanPrize, winners, endAt,
                MAX_ACTIVE).orElseThrow(() -> new ConfigurationException(
                "Ci sono già " + MAX_ACTIVE + " giveaway attivi: attendi o concludine uno."));
        Giveaway giveaway = giveawayDAO.find(guild.getId(), id).orElseThrow();
        String messageId;
        try {
            messageId = channel.sendMessage(new MessageCreateBuilder()
                    .setEmbeds(GiveawayEmbeds.active(giveaway, 0).build())
                    .setComponents(GiveawayEmbeds.joinButton(id, true))
                    .setAllowedMentions(Collections.emptySet()).build()).complete().getId();
        } catch (RuntimeException error) {
            log.warn("Giveaway {} non pubblicato", id, error);
            giveawayDAO.delete(id);
            throw new ConfigurationException("Discord non ha accettato il messaggio: giveaway non creato.");
        }
        giveawayDAO.setMessageId(id, messageId);
        return giveaway;
    }

    public Result end(Member staff, long id) throws ConfigurationException, SQLException {
        Giveaway giveaway = require(staff, id);
        if (giveaway.ended()) {
            throw new ConfigurationException("Il giveaway è già concluso: usa `/giveaway reroll` "
                    + "per estrarre altri vincitori.");
        }
        giveawayDAO.expire(id);
        Result result;
        try {
            result = conclude(staff.getGuild(), id);
        } catch (RuntimeException error) {
            log.warn("Giveaway {} non concluso dal comando", id, error);
            throw new ConfigurationException("Discord non ha risposto: le iscrizioni sono chiuse e "
                    + "l'estrazione verrà ritentata automaticamente.");
        }
        if (result == null) throw new ConfigurationException("Il giveaway è già in fase di chiusura.");
        return result;
    }

    public Result reroll(Member staff, long id, int count) throws ConfigurationException, SQLException {
        Giveaway giveaway = require(staff, id);
        requireWinnerCount(count);
        if (!giveaway.ended()) throw new ConfigurationException("Il giveaway non è ancora concluso.");
        Guild guild = staff.getGuild();
        List<String> candidates = giveawayDAO.getEntries(id);
        candidates.removeAll(Set.copyOf(giveawayDAO.winners(id)));
        List<String> drawn;
        try {
            drawn = draw(guild, candidates, count);
        } catch (RuntimeException error) {
            log.warn("Reroll del giveaway {} non riuscito", id, error);
            throw new ConfigurationException("Discord non ha risposto: nessun nuovo vincitore estratto.");
        }
        List<String> winners = giveawayDAO.addWinners(id, drawn);
        if (winners.isEmpty()) {
            throw new ConfigurationException("Non ci sono altri partecipanti da estrarre.");
        }
        String problem;
        try {
            problem = announce(guild, giveaway, winners, GiveawayEmbeds.reroll(giveaway, winners));
        } catch (RuntimeException error) {
            log.warn("Reroll del giveaway {} non annunciato", id, error);
            problem = "Discord non ha accettato il messaggio.";
        }
        return new Result(giveaway, winners, problem);
    }

    // ---- Estrazione ----

    /**
     * Estrae i vincitori, se non è già stato fatto, e pubblica il risultato.
     * @return null se un altro thread sta già concludendo il giveaway
     */
    private Result conclude(Guild guild, long id) throws SQLException {
        if (!busy.add(id)) return null;
        try {
            Giveaway giveaway = giveawayDAO.find(guild.getId(), id).orElseThrow();
            if (!giveaway.ended()) {
                giveawayDAO.close(id, draw(guild, giveawayDAO.getEntries(id), giveaway.winners()));
            }
            List<String> winners = giveawayDAO.winners(id);
            if (giveaway.announced()) return new Result(giveaway, winners, null);

            String problem = announce(guild, giveaway, winners, GiveawayEmbeds.result(giveaway, winners));
            giveawayDAO.markAnnounced(id);
            if (problem == null) {
                edit(guild, giveaway, GiveawayEmbeds.ended(giveaway, winners, giveawayDAO.getEntries(id).size()), false);
            } else {
                log.warn("Risultato del giveaway {} non pubblicato: {}", id, problem);
            }
            return new Result(giveaway, winners, problem);
        } finally {
            busy.remove(id);
        }
    }

    /** Sceglie a caso tra chi è ancora nel server, fino al numero richiesto. */
    private List<String> draw(Guild guild, List<String> candidates, int count) {
        List<String> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, random);
        List<String> winners = new ArrayList<>();
        for (String candidate : shuffled) {
            if (winners.size() == count) break;
            if (isMember(guild, candidate)) winners.add(candidate);
        }
        return winners;
    }

    private static boolean isMember(Guild guild, String userId) {
        try {
            guild.retrieveMember(UserSnowflake.fromId(userId)).complete();
            return true;
        } catch (ErrorResponseException error) {
            if (error.getErrorResponse() == ErrorResponse.UNKNOWN_MEMBER
                    || error.getErrorResponse() == ErrorResponse.UNKNOWN_USER) return false;
            throw error;
        }
    }

    /**
     * Pubblica un risultato menzionando solo i vincitori.
     * @return null se pubblicato, altrimenti un problema definitivo; gli errori temporanei vengono rilanciati
     */
    private static String announce(Guild guild, Giveaway giveaway, List<String> winners, EmbedBuilder embed) {
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, giveaway.channelId());
        if (channel == null) return "Il canale del giveaway non esiste più.";
        List<String> missing = EventLogService.missingPermissions(guild, channel);
        if (!missing.isEmpty()) {
            return "Nel canale del giveaway al bot mancano i permessi: " + String.join(", ", missing) + ".";
        }
        try {
            channel.sendMessage(new MessageCreateBuilder()
                    .setContent(GiveawayEmbeds.mentions(winners))
                    .setEmbeds(embed.build())
                    .setAllowedMentions(Collections.emptySet())
                    .mentionUsers(winners).build()).complete();
            return null;
        } catch (PermissionException error) {
            return "Al bot mancano i permessi nel canale del giveaway.";
        } catch (ErrorResponseException error) {
            if (PERMANENT_ERRORS.contains(error.getErrorResponse())) {
                return "Il bot non può più scrivere nel canale del giveaway.";
            }
            throw error;
        }
    }

    /** Aggiorna il messaggio originale, che potrebbe essere stato eliminato. */
    private static void edit(Guild guild, Giveaway giveaway, EmbedBuilder embed, boolean open) {
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, giveaway.channelId());
        if (channel == null || giveaway.messageId() == null) return;
        try {
            channel.editMessageById(giveaway.messageId(), new MessageEditBuilder()
                    .setEmbeds(embed.build())
                    .setComponents(GiveawayEmbeds.joinButton(giveaway.id(), open)).build())
                    .queue(null, new ErrorHandler(error ->
                            log.warn("Messaggio del giveaway {} non aggiornato", giveaway.id(), error))
                            .ignore(ErrorResponse.UNKNOWN_MESSAGE));
        } catch (PermissionException error) {
            log.warn("Messaggio del giveaway {} non aggiornato", giveaway.id(), error);
        }
    }

    // ---- Controlli ----

    private Giveaway require(Member staff, long id) throws ConfigurationException, SQLException {
        requireManager(staff);
        return giveawayDAO.find(staff.getGuild().getId(), id).orElseThrow(() ->
                new ConfigurationException("Nessun giveaway con ID " + id + " in questo server."));
    }

    private static void requireManager(Member member) throws ConfigurationException {
        if (!member.hasPermission(Permission.MANAGE_SERVER)) {
            throw new ConfigurationException("Ti serve il permesso **Gestisci server**.");
        }
    }

    private static void requireWinnerCount(int winners) throws ConfigurationException {
        if (winners < 1 || winners > MAX_WINNERS) {
            throw new ConfigurationException("Il numero di vincitori deve essere compreso tra 1 e "
                    + MAX_WINNERS + ".");
        }
    }
}
