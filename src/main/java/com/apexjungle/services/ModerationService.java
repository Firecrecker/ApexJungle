package com.apexjungle.services;

import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.dao.ModerationCaseDAO;
import com.apexjungle.database.dao.WarningDAO;
import com.apexjungle.database.model.GuildConfig;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.database.model.ModerationCase;
import com.apexjungle.database.model.Warning;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.exceptions.PermissionException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.restaction.AuditableRestAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Regole ed esecuzione della moderazione. Ogni metodo verifica i permessi del moderatore;
 * i metodi attendono Discord e il database, quindi vanno chiamati fuori dal thread del gateway.
 */
public class ModerationService {

    private static final Logger log = LoggerFactory.getLogger(ModerationService.class);

    public static final int MAX_REASON_LENGTH = 500;
    public static final int MAX_PURGE = 100;
    public static final int MAX_BAN_DELETE_DAYS = 7;

    /** Messaggi esaminati al massimo da un purge con filtro utente. */
    private static final int PURGE_SCAN_LIMIT = 1_000;
    /** Discord elimina in blocco solo messaggi più recenti di 14 giorni; un'ora di margine. */
    private static final Duration PURGE_MAX_AGE = Duration.ofDays(14).minusHours(1);
    private static final int LOCK_COUNT = 64;

    /** Serializza le azioni sullo stesso utente (o canale) per evitare esecuzioni doppie. */
    private final Object[] locks = new Object[LOCK_COUNT];

    private final GuildDAO guildDAO;
    private final WarningDAO warningDAO;
    private final ModerationCaseDAO caseDAO;
    private final MessageCache messages;

    public enum LogResult { SENT, NOT_CONFIGURED, FAILED }

    public record Outcome(ModerationCase moderationCase, LogResult logResult) {}

    /** Azione rifiutata o fallita; il messaggio è in italiano e può essere mostrato al moderatore. */
    public static class ModerationException extends Exception {
        public ModerationException(String message) { super(message); }
        public ModerationException(String message, Throwable cause) { super(message, cause); }
    }

    public ModerationService(GuildDAO guildDAO, WarningDAO warningDAO, ModerationCaseDAO caseDAO,
                             MessageCache messages) {
        this.guildDAO = guildDAO;
        this.warningDAO = warningDAO;
        this.caseDAO = caseDAO;
        this.messages = messages;
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
    }

    // ---- Warning ----

    public Outcome warn(Member moderator, User target, String reason) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        String validReason = validateReason(reason);
        Guild guild = moderator.getGuild();
        requireMemberTarget(moderator, target);
        return logged(guild, caseDAO.warn(guild.getId(), target.getId(), moderator.getId(), validReason));
    }

    public Outcome clearWarnings(Member moderator, User target) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        Guild guild = moderator.getGuild();
        requireAllowedTarget(moderator, target, fetchMember(guild, target));
        ModerationCase cleared = caseDAO.clearWarnings(guild.getId(), target.getId(), moderator.getId())
                .orElseThrow(() -> new ModerationException("L'utente non ha warning attivi."));
        return logged(guild, cleared);
    }

    public List<Warning> listWarnings(Member moderator, User target) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        return warningDAO.listActive(moderator.getGuild().getId(), target.getId());
    }

    // ---- Case ----

    public List<ModerationCase> listCases(Member moderator, User target, int limit)
            throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        return caseDAO.listByUser(moderator.getGuild().getId(), target.getId(), limit);
    }

    public int countCases(Member moderator, User target) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        return caseDAO.countByUser(moderator.getGuild().getId(), target.getId());
    }

    public Optional<ModerationCase> findCase(Member moderator, long id) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        return caseDAO.find(moderator.getGuild().getId(), id);
    }

    // ---- Azioni su Discord ----

    public Outcome timeout(Member moderator, User target, Duration duration, String reason)
            throws ModerationException, SQLException {
        requirePermission(moderator, Permission.MODERATE_MEMBERS);
        String validReason = validateReason(reason);
        if (duration == null || duration.toSeconds() < 1 || duration.compareTo(DurationParser.MAX) > 0) {
            throw new ModerationException("La durata deve essere compresa tra 1 secondo e 28 giorni.");
        }
        Guild guild = moderator.getGuild();
        ModerationCase done;
        synchronized (lockFor(guild, target.getId())) {
            Member member = requireMemberTarget(moderator, target);
            requireBotCanAct(guild, member, Permission.MODERATE_MEMBERS);
            if (member.hasPermission(Permission.ADMINISTRATOR)) {
                throw new ModerationException("Discord non consente il timeout degli amministratori.");
            }
            done = execute(moderator, target.getId(), ModerationAction.TIMEOUT, validReason,
                    duration.toSeconds(), opened -> guild.timeoutFor(target, duration));
        }
        return logged(guild, done);
    }

    public Outcome kick(Member moderator, User target, String reason) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.KICK_MEMBERS);
        String validReason = validateReason(reason);
        Guild guild = moderator.getGuild();
        ModerationCase done;
        synchronized (lockFor(guild, target.getId())) {
            Member member = requireMemberTarget(moderator, target);
            requireBotCanAct(guild, member, Permission.KICK_MEMBERS);
            done = execute(moderator, target.getId(), ModerationAction.KICK, validReason,
                    null, opened -> guild.kick(target));
        }
        return logged(guild, done);
    }

    /** Il ban è possibile anche per utenti che non sono nel server. */
    public Outcome ban(Member moderator, User target, String reason, int deleteMessageDays)
            throws ModerationException, SQLException {
        requirePermission(moderator, Permission.BAN_MEMBERS);
        String validReason = validateReason(reason);
        if (deleteMessageDays < 0 || deleteMessageDays > MAX_BAN_DELETE_DAYS) {
            throw new ModerationException("I giorni di messaggi da cancellare devono essere tra 0 e "
                    + MAX_BAN_DELETE_DAYS + ".");
        }
        Guild guild = moderator.getGuild();
        ModerationCase done;
        synchronized (lockFor(guild, target.getId())) {
            Member member = fetchMember(guild, target);
            requireAllowedTarget(moderator, target, member);
            requireBotCanAct(guild, member, Permission.BAN_MEMBERS);
            if (isBanned(guild, target)) throw new ModerationException("L'utente è già bannato.");
            done = execute(moderator, target.getId(), ModerationAction.BAN, validReason,
                    null, opened -> guild.ban(target, deleteMessageDays, TimeUnit.DAYS));
        }
        return logged(guild, done);
    }

    public Outcome unban(Member moderator, User target) throws ModerationException, SQLException {
        requirePermission(moderator, Permission.BAN_MEMBERS);
        Guild guild = moderator.getGuild();
        requireBotCanAct(guild, null, Permission.BAN_MEMBERS);
        ModerationCase done;
        synchronized (lockFor(guild, target.getId())) {
            if (!isBanned(guild, target)) throw new ModerationException("L'utente non è bannato.");
            done = execute(moderator, target.getId(), ModerationAction.UNBAN, null,
                    null, opened -> guild.unban(target));
        }
        return logged(guild, done);
    }

    /** @param author limita l'eliminazione ai messaggi di un utente; null per tutti */
    public Outcome purge(Member moderator, GuildMessageChannel channel, int amount, User author)
            throws ModerationException, SQLException {
        if (!moderator.hasPermission(channel, Permission.MESSAGE_MANAGE)) {
            throw missingPermission(Permission.MESSAGE_MANAGE);
        }
        if (amount < 1 || amount > MAX_PURGE) {
            throw new ModerationException("La quantità deve essere compresa tra 1 e " + MAX_PURGE + ".");
        }
        Guild guild = moderator.getGuild();
        Member self = guild.getSelfMember();
        for (Permission permission : new Permission[]{Permission.MESSAGE_MANAGE, Permission.MESSAGE_HISTORY}) {
            if (!self.hasPermission(channel, permission)) throw missingBotPermission(permission);
        }
        if (author != null && !author.getId().equals(moderator.getId())
                && !author.getId().equals(self.getId())) {
            requireAllowedTarget(moderator, author, fetchMember(guild, author));
        }

        ModerationCase done;
        synchronized (lockFor(guild, channel.getId())) {
            List<String> messageIds = findDeletableMessages(channel, amount, author);
            if (messageIds.isEmpty()) {
                throw new ModerationException("Nessun messaggio eliminabile trovato: "
                        + "Discord non consente di eliminare in blocco quelli più vecchi di 14 giorni.");
            }
            ModerationCase opened = caseDAO.open(guild.getId(), author == null ? null : author.getId(),
                    moderator.getId(), ModerationAction.PURGE, null, null, channel.getId());
            // Il purge ha già il proprio case: i log degli eventi non devono ripeterlo.
            messages.suppressDeletions(messageIds);
            try {
                done = run(opened, messageIds.size(), () -> {
                    // L'API di eliminazione in blocco richiede almeno due messaggi.
                    if (messageIds.size() == 1) channel.deleteMessageById(messageIds.get(0)).complete();
                    else channel.deleteMessagesByIds(messageIds).complete();
                });
            } catch (ModerationException error) {
                messages.restoreDeletions(messageIds);
                throw error;
            }
        }
        return logged(guild, done);
    }

    // ---- Configurazione ----

    /** @param channel canale dei log di moderazione; null per disattivarli */
    public void setLogChannel(Member administrator, GuildMessageChannel channel)
            throws ModerationException, SQLException {
        requirePermission(administrator, Permission.ADMINISTRATOR);
        if (channel != null) {
            Member self = administrator.getGuild().getSelfMember();
            for (Permission permission : new Permission[]{Permission.VIEW_CHANNEL,
                    Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS}) {
                if (!self.hasPermission(channel, permission)) throw missingBotPermission(permission);
            }
        }
        guildDAO.setModlogChannel(administrator.getGuild().getId(), channel == null ? null : channel.getId());
    }

    public Optional<String> getLogChannelId(Member administrator) throws ModerationException, SQLException {
        requirePermission(administrator, Permission.ADMINISTRATOR);
        return findLogChannelId(administrator.getGuild());
    }

    // ---- Esecuzione ----

    @FunctionalInterface
    private interface DiscordRequest {
        AuditableRestAction<Void> create(ModerationCase opened);
    }

    private ModerationCase execute(Member moderator, String targetId, ModerationAction action, String reason,
                                   Long durationSeconds, DiscordRequest request)
            throws ModerationException, SQLException {
        ModerationCase opened = caseDAO.open(moderator.getGuild().getId(), targetId, moderator.getId(),
                action, reason, durationSeconds, null);
        return run(opened, null, () -> request.create(opened).reason(auditReason(opened)).complete());
    }

    /** Invia l'azione a Discord e ne registra l'esito nel case già aperto. */
    private ModerationCase run(ModerationCase opened, Integer affectedCount, Runnable request)
            throws ModerationException {
        try {
            request.run();
        } catch (RuntimeException error) {
            throw recordFailure(opened, error);
        }
        try {
            return caseDAO.complete(opened, affectedCount);
        } catch (SQLException error) {
            log.error("Azione eseguita ma case {} non aggiornato", opened.id(), error);
            throw new ModerationException("L'azione è stata eseguita su Discord, ma il case #"
                    + opened.id() + " non è stato aggiornato nel database.", error);
        }
    }

    private ModerationException recordFailure(ModerationCase opened, RuntimeException error) {
        if (!isDefiniteRefusal(error)) {
            log.error("Esito non confermato per il case {}", opened.id(), error);
            return new ModerationException("Discord non ha risposto correttamente: esito non confermato. "
                    + "Verifica nel server prima di riprovare (case #" + opened.id() + ").", error);
        }
        log.warn("Azione rifiutata per il case {}: {}", opened.id(), error.getMessage());
        try {
            caseDAO.fail(opened);
        } catch (SQLException databaseError) {
            log.error("Impossibile registrare il fallimento del case {}", opened.id(), databaseError);
        }
        return new ModerationException(describe(error) + " Case #" + opened.id() + " non eseguito.", error);
    }

    /** Vero solo se è certo che Discord non abbia eseguito l'azione. */
    private static boolean isDefiniteRefusal(RuntimeException error) {
        if (error instanceof PermissionException || error instanceof IllegalArgumentException) return true;
        if (!(error instanceof ErrorResponseException response)) return false;
        int httpStatus = response.getResponse().code;
        return httpStatus >= 400 && httpStatus < 500;
    }

    private static String describe(RuntimeException error) {
        if (error instanceof PermissionException) return "Il bot non ha i permessi necessari.";
        if (error instanceof ErrorResponseException response) {
            return switch (response.getErrorResponse()) {
                case MISSING_PERMISSIONS, MISSING_ACCESS -> "Il bot non ha i permessi necessari.";
                case UNKNOWN_MEMBER -> "L'utente non è più nel server.";
                case UNKNOWN_USER -> "Utente non trovato.";
                case UNKNOWN_BAN -> "L'utente non è bannato.";
                case UNKNOWN_MESSAGE -> "Il messaggio è già stato eliminato.";
                default -> "Discord ha rifiutato la richiesta.";
            };
        }
        return "Richiesta non valida.";
    }

    private static String auditReason(ModerationCase opened) {
        String text = "Case #" + opened.id() + " | Moderatore " + opened.moderatorId()
                + (opened.reason() == null ? "" : " | " + opened.reason());
        return text.length() <= AuditableRestAction.MAX_REASON_LENGTH
                ? text : text.substring(0, AuditableRestAction.MAX_REASON_LENGTH);
    }

    private List<String> findDeletableMessages(GuildMessageChannel channel, int amount, User author)
            throws ModerationException {
        List<String> ids = new ArrayList<>();
        OffsetDateTime oldest = OffsetDateTime.now().minus(PURGE_MAX_AGE);
        int scanned = 0;
        try {
            for (Message message : channel.getIterableHistory().cache(false)) {
                // La cronologia parte dal più recente: dal primo troppo vecchio in poi ci si ferma.
                if (ids.size() == amount || ++scanned > PURGE_SCAN_LIMIT
                        || message.getTimeCreated().isBefore(oldest)) break;
                if (author != null && !message.getAuthor().getId().equals(author.getId())) continue;
                if (message.getType().canDelete()) ids.add(message.getId());
            }
        } catch (RuntimeException error) {
            throw lookupFailure("la cronologia del canale", error);
        }
        return ids;
    }

    // ---- Controlli ----

    private static void requirePermission(Member moderator, Permission permission) throws ModerationException {
        if (!moderator.hasPermission(permission)) throw missingPermission(permission);
    }

    private static ModerationException missingPermission(Permission permission) {
        return new ModerationException("Ti serve il permesso **" + nameOf(permission) + "**.");
    }

    private static ModerationException missingBotPermission(Permission permission) {
        return new ModerationException("Al bot manca il permesso **" + nameOf(permission) + "**.");
    }

    private static String nameOf(Permission permission) {
        return switch (permission) {
            case ADMINISTRATOR -> "Amministratore";
            case MODERATE_MEMBERS -> "Metti in timeout i membri";
            case KICK_MEMBERS -> "Espelli membri";
            case BAN_MEMBERS -> "Banna membri";
            case MESSAGE_MANAGE -> "Gestisci messaggi";
            case MESSAGE_HISTORY -> "Leggi cronologia messaggi";
            case VIEW_CHANNEL -> "Visualizza canale";
            case MESSAGE_SEND -> "Invia messaggi";
            case MESSAGE_EMBED_LINKS -> "Incorpora link";
            default -> permission.getName();
        };
    }

    private Member requireMemberTarget(Member moderator, User target) throws ModerationException {
        Member member = fetchMember(moderator.getGuild(), target);
        requireAllowedTarget(moderator, target, member);
        if (member == null) throw new ModerationException("L'utente non è nel server.");
        return member;
    }

    /** @param member null se l'utente non è nel server: in quel caso non esiste una gerarchia */
    private static void requireAllowedTarget(Member moderator, User target, Member member)
            throws ModerationException {
        if (target.getId().equals(moderator.getId())) {
            throw new ModerationException("Non puoi usare questo comando su te stesso.");
        }
        if (target.getId().equals(moderator.getGuild().getSelfMember().getId())) {
            throw new ModerationException("Non puoi usare questo comando su ApexJungle.");
        }
        if (member == null) return;
        if (member.isOwner()) {
            throw new ModerationException("Non puoi agire sul proprietario del server.");
        }
        if (!moderator.canInteract(member)) {
            throw new ModerationException("Non puoi agire su un membro con ruolo pari o superiore al tuo.");
        }
    }

    private static void requireBotCanAct(Guild guild, Member target, Permission permission)
            throws ModerationException {
        Member self = guild.getSelfMember();
        if (!self.hasPermission(permission)) throw missingBotPermission(permission);
        if (target != null && !self.canInteract(target)) {
            throw new ModerationException("Il ruolo del bot deve essere più alto di quello dell'utente.");
        }
    }

    private static String validateReason(String reason) throws ModerationException {
        if (reason == null || reason.isBlank()) return null;
        String trimmed = reason.trim();
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new ModerationException("Il motivo può contenere al massimo "
                    + MAX_REASON_LENGTH + " caratteri.");
        }
        return trimmed;
    }

    /** Legge il membro da Discord, così ruoli e presenza nel server sono aggiornati. */
    private static Member fetchMember(Guild guild, User user) throws ModerationException {
        try {
            return guild.retrieveMember(user).useCache(false).complete();
        } catch (ErrorResponseException error) {
            if (error.getErrorResponse() == ErrorResponse.UNKNOWN_MEMBER
                    || error.getErrorResponse() == ErrorResponse.UNKNOWN_USER) return null;
            throw lookupFailure("i dati dell'utente", error);
        }
    }

    private static boolean isBanned(Guild guild, User user) throws ModerationException {
        try {
            guild.retrieveBan(user).complete();
            return true;
        } catch (ErrorResponseException error) {
            if (error.getErrorResponse() == ErrorResponse.UNKNOWN_BAN) return false;
            throw lookupFailure("lo stato del ban", error);
        }
    }

    private static ModerationException lookupFailure(String subject, RuntimeException error) {
        log.warn("Impossibile leggere {}", subject, error);
        return new ModerationException("Impossibile leggere " + subject
                + " da Discord. Nessuna azione eseguita.", error);
    }

    private Object lockFor(Guild guild, String id) {
        return locks[Math.floorMod((guild.getId() + ":" + id).hashCode(), locks.length)];
    }

    // ---- Canale di log ----

    private Optional<String> findLogChannelId(Guild guild) throws SQLException {
        return guildDAO.find(guild.getId()).map(GuildConfig::modlogChannel).filter(id -> !id.isBlank());
    }

    /** L'azione è già avvenuta: un problema del log viene segnalato, non annulla il risultato. */
    private Outcome logged(Guild guild, ModerationCase moderationCase) {
        try {
            Optional<String> channelId = findLogChannelId(guild);
            if (channelId.isEmpty()) return new Outcome(moderationCase, LogResult.NOT_CONFIGURED);
            GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, channelId.get());
            if (channel == null) {
                log.warn("Canale di moderazione {} non trovato nel server {}", channelId.get(), guild.getId());
                return new Outcome(moderationCase, LogResult.FAILED);
            }
            channel.sendMessageEmbeds(ModerationEmbeds.caseEmbed(moderationCase).build()).complete();
            return new Outcome(moderationCase, LogResult.SENT);
        } catch (SQLException | RuntimeException error) {
            log.warn("Log di moderazione non inviato per il case {}", moderationCase.id(), error);
            return new Outcome(moderationCase, LogResult.FAILED);
        }
    }
}
