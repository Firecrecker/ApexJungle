package com.apexjungle.services;

import com.apexjungle.database.dao.EventLogDAO;
import com.apexjungle.database.model.EventLogSettings;
import com.apexjungle.database.model.LogEventType;
import com.apexjungle.services.MessageCache.CachedMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.AuditLogChange;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.audit.AuditLogKey;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/** Decide quali eventi registrare e li invia al canale configurato, senza salvarli nel database. */
public class EventLogService {

    private static final Logger log = LoggerFactory.getLogger(EventLogService.class);

    /** Embed in attesa di invio per server: oltre, durante un'ondata di eventi, vengono scartati. */
    static final int MAX_PENDING = 200;

    /** Aggiornamenti di messaggi non in memoria: oltre questo tempo non sono modifiche dell'autore. */
    private static final Duration RECENT_EDIT = Duration.ofMinutes(2);
    private static final long WARNING_INTERVAL_MS = Duration.ofMinutes(10).toMillis();
    private static final Permission[] CHANNEL_PERMISSIONS =
            {Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS};

    private final EventLogDAO eventLogDAO;
    private final MessageCache messages;
    private final Predicate<GuildMessageChannel> excludedChannel;
    private final Map<String, EventLogSettings> settingsByGuild = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> pendingByGuild = new ConcurrentHashMap<>();
    private final Map<String, Long> lastWarningByGuild = new ConcurrentHashMap<>();

    public EventLogService(EventLogDAO eventLogDAO, MessageCache messages,
                           Predicate<GuildMessageChannel> excludedChannel) {
        this.eventLogDAO = eventLogDAO;
        this.messages = messages;
        this.excludedChannel = excludedChannel;
    }

    // ---- Messaggi ----

    /** Conserva in memoria un messaggio, per descriverlo se verrà modificato o eliminato. */
    public void remember(GuildMessageChannel channel, Message message) {
        EventLogSettings settings = settingsOf(channel.getGuild());
        if (!settings.logs(LogEventType.MESSAGE_DELETE) && !settings.logs(LogEventType.MESSAGE_EDIT)) return;
        messages.put(message.getId(), snapshot(channel.getGuild(), message, settings.includeContent()));
    }

    public void messageEdited(GuildMessageChannel channel, Message message) {
        Guild guild = channel.getGuild();
        EventLogSettings settings = settingsOf(guild);
        CachedMessage before = messages.get(message.getId());
        CachedMessage after = snapshot(guild, message, settings.includeContent());
        remember(channel, message);

        if (!settings.logs(LogEventType.MESSAGE_EDIT) || after.bot()) return;
        // Discord invia un aggiornamento anche per anteprime dei link e messaggi fissati.
        if (before != null ? before.fingerprint() == after.fingerprint() : !isRecentEdit(message)) return;
        if (excludedChannel.test(channel)) return;
        send(guild, settings, EventLogEmbeds.messageEdited(channel.getId(), message.getJumpUrl(),
                before, after, settings.includeContent()));
    }

    public void messageDeleted(GuildMessageChannel channel, String messageId) {
        Guild guild = channel.getGuild();
        EventLogSettings settings = settingsOf(guild);
        CachedMessage message = messages.remove(messageId);
        if (!settings.logs(LogEventType.MESSAGE_DELETE) || messages.isDeletionSuppressed(messageId)) return;
        if (message == null && channel.getId().equals(settings.channelId())) return;
        if (message != null && message.bot()) return;
        if (excludedChannel.test(channel)) return;
        send(guild, settings, EventLogEmbeds.messageDeleted(channel.getId(), messageId, message,
                settings.includeContent()));
    }

    public void messagesBulkDeleted(GuildMessageChannel channel, List<String> messageIds) {
        Guild guild = channel.getGuild();
        EventLogSettings settings = settingsOf(guild);
        int total = 0;
        List<CachedMessage> known = new ArrayList<>();
        for (String id : messageIds) {
            CachedMessage message = messages.remove(id);
            if (messages.isDeletionSuppressed(id) || (message != null && message.bot())) continue;
            total++;
            if (message != null) known.add(message);
        }
        if (total == 0 || !settings.logs(LogEventType.MESSAGE_DELETE) || excludedChannel.test(channel)) return;
        send(guild, settings, EventLogEmbeds.messagesBulkDeleted(channel.getId(), total, known,
                settings.includeContent()));
    }

    private static CachedMessage snapshot(Guild guild, Message message, boolean includeContent) {
        User author = message.getAuthor();
        List<String> attachments = message.getAttachments().stream()
                .map(Message.Attachment::getFileName).toList();
        return new CachedMessage(guild.getId(), author.getId(), author.isBot() || message.isWebhookMessage(),
                Objects.hash(message.getContentRaw(), attachments),
                includeContent ? message.getContentRaw() : null,
                includeContent ? attachments : List.of());
    }

    private static boolean isRecentEdit(Message message) {
        OffsetDateTime edited = message.getTimeEdited();
        return edited != null && edited.isAfter(OffsetDateTime.now().minus(RECENT_EDIT));
    }

    // ---- Membri ----

    public void memberJoined(Member member) {
        Guild guild = member.getGuild();
        EventLogSettings settings = settingsOf(guild);
        if (!settings.logs(LogEventType.MEMBER_JOIN)) return;
        send(guild, settings, EventLogEmbeds.memberJoined(member.getUser(), guild.getMemberCount()));
    }

    public void memberLeft(Guild guild, User user) {
        EventLogSettings settings = settingsOf(guild);
        if (!settings.logs(LogEventType.MEMBER_LEAVE)) return;
        send(guild, settings, EventLogEmbeds.memberLeft(user, guild.getMemberCount()));
    }

    /** @param left   null se il membro è entrato in vocale
     *  @param joined null se il membro è uscito dalla vocale */
    public void voiceChanged(Member member, AudioChannel left, AudioChannel joined) {
        Guild guild = member.getGuild();
        EventLogSettings settings = settingsOf(guild);
        if (!settings.logs(LogEventType.VOICE) || member.getUser().isBot()) return;
        send(guild, settings, EventLogEmbeds.voiceChanged(member.getId(),
                left == null ? null : left.getId(), joined == null ? null : joined.getId()));
    }

    /**
     * Ban, timeout, nickname e ruoli: il registro di controllo indica anche chi ha agito,
     * quindi permette di escludere le azioni di questo bot.
     */
    public void auditEntry(Guild guild, AuditLogEntry entry) {
        if (entry.getUserId().equals(guild.getSelfMember().getId())) return;
        EventLogSettings settings = settingsOf(guild);
        String target = entry.getTargetId();
        String actor = entry.getUserId();
        switch (entry.getType()) {
            case BAN -> {
                if (settings.logs(LogEventType.BAN)) {
                    send(guild, settings, EventLogEmbeds.ban(target, actor, entry.getReason()));
                }
            }
            case UNBAN -> {
                if (settings.logs(LogEventType.BAN)) {
                    send(guild, settings, EventLogEmbeds.unban(target, actor, entry.getReason()));
                }
            }
            case MEMBER_UPDATE -> {
                AuditLogChange timeout = entry.getChangeByKey(AuditLogKey.MEMBER_TIME_OUT);
                if (timeout != null && settings.logs(LogEventType.TIMEOUT)) {
                    Object until = timeout.getNewValue();
                    send(guild, settings, until == null
                            ? EventLogEmbeds.timeoutRemoved(target, actor, entry.getReason())
                            : EventLogEmbeds.timeoutAdded(target, actor, entry.getReason(),
                                    OffsetDateTime.parse(until.toString())));
                }
                AuditLogChange nickname = entry.getChangeByKey(AuditLogKey.MEMBER_NICK);
                if (nickname != null && settings.logs(LogEventType.NICKNAME)) {
                    send(guild, settings, EventLogEmbeds.nicknameChanged(target, actor,
                            nickname.getOldValue(), nickname.getNewValue()));
                }
            }
            case MEMBER_ROLE_UPDATE -> {
                List<String> added = roleIds(entry.getChangeByKey(AuditLogKey.MEMBER_ROLES_ADD));
                List<String> removed = roleIds(entry.getChangeByKey(AuditLogKey.MEMBER_ROLES_REMOVE));
                if (settings.logs(LogEventType.ROLE) && !(added.isEmpty() && removed.isEmpty())) {
                    send(guild, settings, EventLogEmbeds.rolesChanged(target, actor, added, removed));
                }
            }
            default -> { }
        }
    }

    private static List<String> roleIds(AuditLogChange change) {
        if (change == null) return List.of();
        Object value = change.getNewValue();
        if (!(value instanceof List<?> roles)) return List.of();
        return roles.stream()
                .filter(role -> role instanceof Map<?, ?>)
                .map(role -> String.valueOf(((Map<?, ?>) role).get("id")))
                .toList();
    }

    // ---- Configurazione ----

    public EventLogSettings settings(Member administrator) throws ConfigurationException, SQLException {
        requireAdministrator(administrator);
        return loadSettings(administrator.getGuild().getId());
    }

    /** @param channel null per disattivare il logging */
    public void setChannel(Member administrator, GuildMessageChannel channel)
            throws ConfigurationException, SQLException {
        requireAdministrator(administrator);
        Guild guild = administrator.getGuild();
        if (channel != null) {
            List<String> missing = missingPermissions(guild, channel);
            if (!missing.isEmpty()) {
                throw new ConfigurationException("In quel canale al bot mancano i permessi: "
                        + String.join(", ", missing) + ".");
            }
        }
        update(guild.getId(), () -> eventLogDAO.setChannel(guild.getId(), channel == null ? null : channel.getId()));
        if (channel == null) messages.forgetGuild(guild.getId());
    }

    public void setContentIncluded(Member administrator, boolean include)
            throws ConfigurationException, SQLException {
        requireAdministrator(administrator);
        String guildId = administrator.getGuild().getId();
        update(guildId, () -> eventLogDAO.setIncludeContent(guildId, include));
        if (!include) messages.forgetGuild(guildId);
    }

    public void setTypeEnabled(Member administrator, LogEventType type, boolean enabled)
            throws ConfigurationException, SQLException {
        requireAdministrator(administrator);
        String guildId = administrator.getGuild().getId();
        update(guildId, () -> eventLogDAO.setTypeEnabled(guildId, type, enabled));
    }

    /** Motivi per cui i log potrebbero non arrivare o essere incompleti. */
    public List<String> problems(Member administrator) throws ConfigurationException, SQLException {
        EventLogSettings settings = settings(administrator);
        if (settings.channelId() == null) return List.of();
        Guild guild = administrator.getGuild();
        List<String> problems = new ArrayList<>();
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, settings.channelId());
        if (channel == null) {
            problems.add("Il canale configurato non esiste più.");
        } else {
            List<String> missing = missingPermissions(guild, channel);
            if (!missing.isEmpty()) {
                problems.add("Nel canale dei log al bot mancano: " + String.join(", ", missing) + ".");
            }
        }
        if (!guild.getSelfMember().hasPermission(Permission.VIEW_AUDIT_LOGS)) {
            problems.add("Senza il permesso Visualizza registro attività il bot non riceve "
                    + "ban, timeout, nickname e ruoli.");
        }
        return problems;
    }

    static void requireAdministrator(Member member) throws ConfigurationException {
        if (!member.hasPermission(Permission.ADMINISTRATOR)) {
            throw new ConfigurationException("Ti serve il permesso **Amministratore**.");
        }
    }

    /** Permessi che mancano al bot per inviare un embed in un canale. */
    static List<String> missingPermissions(Guild guild, GuildMessageChannel channel) {
        List<String> missing = new ArrayList<>();
        for (Permission permission : CHANNEL_PERMISSIONS) {
            if (guild.getSelfMember().hasPermission(channel, permission)) continue;
            missing.add(switch (permission) {
                case VIEW_CHANNEL -> "Visualizza canale";
                case MESSAGE_SEND -> "Invia messaggi";
                default -> "Incorpora link";
            });
        }
        return missing;
    }

    @FunctionalInterface
    private interface DatabaseWrite {
        void run() throws SQLException;
    }

    /** Scrittura e ricarica sono serializzate con loadSettings: la memoria non resta indietro. */
    private synchronized void update(String guildId, DatabaseWrite write) throws SQLException {
        write.run();
        settingsByGuild.remove(guildId);
        loadSettings(guildId);
    }

    private EventLogSettings loadSettings(String guildId) throws SQLException {
        EventLogSettings cached = settingsByGuild.get(guildId);
        if (cached != null) return cached;
        synchronized (this) {
            cached = settingsByGuild.get(guildId);
            if (cached != null) return cached;
            EventLogSettings loaded = eventLogDAO.load(guildId);
            settingsByGuild.put(guildId, loaded);
            return loaded;
        }
    }

    private EventLogSettings settingsOf(Guild guild) {
        try {
            return loadSettings(guild.getId());
        } catch (SQLException error) {
            log.error("Impostazioni dei log non leggibili per il server {}", guild.getId(), error);
            return new EventLogSettings(null, false, Set.of());
        }
    }

    // ---- Invio ----

    private void send(Guild guild, EventLogSettings settings, EmbedBuilder embed) {
        String guildId = guild.getId();
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, settings.channelId());
        if (channel == null) {
            warn(guildId, "canale " + settings.channelId() + " non trovato", null);
            return;
        }
        List<String> missing = missingPermissions(guild, channel);
        if (!missing.isEmpty()) {
            warn(guildId, "permessi mancanti: " + missing, null);
            return;
        }
        AtomicInteger pending = pendingByGuild.computeIfAbsent(guildId, id -> new AtomicInteger());
        if (pending.incrementAndGet() > MAX_PENDING) {
            pending.decrementAndGet();
            warn(guildId, "troppi eventi in attesa, alcuni sono stati scartati", null);
            return;
        }
        try {
            channel.sendMessageEmbeds(embed.build()).queue(
                    sent -> pending.decrementAndGet(),
                    error -> {
                        pending.decrementAndGet();
                        warn(guildId, "invio non riuscito", error);
                    });
        } catch (RuntimeException error) {
            pending.decrementAndGet();
            warn(guildId, "invio non riuscito", error);
        }
    }

    int pending(String guildId) {
        AtomicInteger pending = pendingByGuild.get(guildId);
        return pending == null ? 0 : pending.get();
    }

    /** Un avviso ogni dieci minuti per server: un canale rotto non deve riempire i log del bot. */
    private void warn(String guildId, String problem, Throwable error) {
        long now = System.currentTimeMillis();
        Long previous = lastWarningByGuild.get(guildId);
        if (previous != null && now - previous < WARNING_INTERVAL_MS) return;
        lastWarningByGuild.put(guildId, now);
        log.warn("Log eventi non inviati nel server {}: {}", guildId, problem, error);
    }
}
