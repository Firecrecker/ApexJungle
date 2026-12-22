package com.apexjungle.services;

import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.model.GuildConfig;
import com.apexjungle.database.model.WelcomeFeature;
import com.apexjungle.panels.PanelService;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Messaggi di benvenuto e uscita e ruolo automatico per i nuovi membri. */
public class WelcomeService {

    private static final Logger log = LoggerFactory.getLogger(WelcomeService.class);

    public static final int MAX_MESSAGE_LENGTH = 1_500;

    /** Un ruolo con uno di questi permessi non può essere assegnato a chiunque entri. */
    private static final Set<Permission> STAFF_PERMISSIONS = EnumSet.of(
            Permission.ADMINISTRATOR, Permission.MANAGE_SERVER, Permission.MANAGE_ROLES,
            Permission.MANAGE_CHANNEL, Permission.MANAGE_WEBHOOKS, Permission.MANAGE_GUILD_EXPRESSIONS,
            Permission.MANAGE_EVENTS, Permission.MANAGE_THREADS, Permission.VIEW_AUDIT_LOGS,
            Permission.KICK_MEMBERS, Permission.BAN_MEMBERS, Permission.MODERATE_MEMBERS,
            Permission.MESSAGE_MANAGE, Permission.NICKNAME_MANAGE, Permission.VOICE_MUTE_OTHERS,
            Permission.VOICE_DEAF_OTHERS, Permission.VOICE_MOVE_OTHERS);

    private final GuildDAO guildDAO;
    private final PanelService panelService;

    public WelcomeService(GuildDAO guildDAO, PanelService panelService) {
        this.guildDAO = guildDAO;
        this.panelService = panelService;
    }

    // ---- Eventi ----

    public void memberJoined(Member member) {
        if (member.getUser().isBot()) return;
        Guild guild = member.getGuild();
        configOf(guild).ifPresent(config -> {
            send(guild, config, WelcomeFeature.WELCOME, config.welcomeMsg(), member.getUser());
            // Chi deve ancora accettare le regole riceve il ruolo in memberAccepted.
            if (!member.isPending()) assignRole(guild, config, member);
        });
    }

    /** Il membro ha accettato le regole del server. */
    public void memberAccepted(Member member) {
        if (member.getUser().isBot() || member.isPending()) return;
        Guild guild = member.getGuild();
        configOf(guild).ifPresent(config -> assignRole(guild, config, member));
    }

    public void memberLeft(Guild guild, User user) {
        if (user.isBot()) return;
        configOf(guild).ifPresent(config ->
                send(guild, config, WelcomeFeature.GOODBYE, config.goodbyeMsg(), user));
    }

    private Optional<GuildConfig> configOf(Guild guild) {
        try {
            return guildDAO.find(guild.getId());
        } catch (SQLException error) {
            log.error("Configurazione di benvenuto non leggibile per il server {}", guild.getId(), error);
            return Optional.empty();
        }
    }

    private void send(Guild guild, GuildConfig config, WelcomeFeature feature, String template, User user) {
        if (!config.enabled(feature)) return;
        String problem = channelProblem(guild, config.target(feature));
        if (problem != null) {
            log.warn("{} non inviato nel server {}: {}", feature.label, guild.getId(), problem);
            return;
        }
        // Le menzioni negli embed non notificano: solo il nuovo membro è citato nel contenuto.
        MessageCreateBuilder message = new MessageCreateBuilder()
                .setEmbeds(WelcomeEmbeds.message(feature, template, guild, user).build())
                .setAllowedMentions(Collections.emptySet());
        if (feature == WelcomeFeature.WELCOME) {
            message.setContent("<@" + user.getId() + ">").mentionUsers(user.getId());
        }
        try {
            guild.getChannelById(GuildMessageChannel.class, config.target(feature))
                    .sendMessage(message.build())
                    .queue(null, error -> logFailure(feature, guild, error));
        } catch (RuntimeException error) {
            logFailure(feature, guild, error);
        }
    }

    private void assignRole(Guild guild, GuildConfig config, Member member) {
        if (!config.autoroleEnabled()) return;
        Role role = findRole(guild, config.autoroleId());
        String problem = roleProblem(guild, role);
        if (problem != null) {
            log.warn("Autorole non assegnato nel server {}: {}", guild.getId(), problem);
            return;
        }
        try {
            guild.addRoleToMember(member, role).reason("Autorole")
                    .queue(null, error -> logFailure(WelcomeFeature.AUTOROLE, guild, error));
        } catch (RuntimeException error) {
            logFailure(WelcomeFeature.AUTOROLE, guild, error);
        }
    }

    private static void logFailure(WelcomeFeature feature, Guild guild, Throwable error) {
        log.warn("{} non riuscito nel server {}", feature.label, guild.getId(), error);
    }

    // ---- Configurazione ----

    public GuildConfig settings(Member administrator) throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        return guildDAO.getOrCreate(administrator.getGuild().getId());
    }

    /** Imposta il canale di benvenuto o di uscita e attiva la funzione. */
    public void setChannel(Member administrator, WelcomeFeature feature, GuildMessageChannel channel)
            throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        requireMessageFeature(feature);
        Guild guild = administrator.getGuild();
        refuseIf(channelProblem(guild, channel.getId()));
        guildDAO.enableFeature(guild.getId(), feature, channel.getId());
    }

    /** Imposta il ruolo dei nuovi membri e attiva l'autorole. */
    public void setRole(Member administrator, Role role) throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        requireAssignableBy(administrator, role);
        guildDAO.enableFeature(administrator.getGuild().getId(), WelcomeFeature.AUTOROLE, role.getId());
    }

    /** @param text vuoto per tornare al messaggio predefinito */
    public void setMessage(Member administrator, WelcomeFeature feature, String text)
            throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        requireMessageFeature(feature);
        String message = text == null || text.isBlank() ? null : text.strip();
        if (message != null && message.length() > MAX_MESSAGE_LENGTH) {
            throw new ConfigurationException("Il messaggio può avere al massimo "
                    + MAX_MESSAGE_LENGTH + " caratteri.");
        }
        String guildId = administrator.getGuild().getId();
        if (feature == WelcomeFeature.WELCOME) guildDAO.setWelcomeMsg(guildId, message);
        else guildDAO.setGoodbyeMsg(guildId, message);
    }

    /** Riattiva una funzione già configurata, ripetendo i controlli. */
    public void activate(Member administrator, WelcomeFeature feature)
            throws ConfigurationException, SQLException {
        String target = settings(administrator).target(feature);
        Guild guild = administrator.getGuild();
        if (target == null) {
            throw new ConfigurationException(feature == WelcomeFeature.AUTOROLE
                    ? "Imposta prima il ruolo con `/welcome ruolo`."
                    : "Imposta prima il canale con `/welcome canale`.");
        }
        if (feature == WelcomeFeature.AUTOROLE) requireAssignableBy(administrator, findRole(guild, target));
        else refuseIf(channelProblem(guild, target));
        guildDAO.setFeatureEnabled(guild.getId(), feature, true);
    }

    /** @param feature null per disattivare tutte le funzioni */
    public void deactivate(Member administrator, WelcomeFeature feature)
            throws ConfigurationException, SQLException {
        EventLogService.requireAdministrator(administrator);
        String guildId = administrator.getGuild().getId();
        if (feature == null) guildDAO.disableWelcomeFeatures(guildId);
        else guildDAO.setFeatureEnabled(guildId, feature, false);
    }

    /** Messaggio come apparirebbe per l'amministratore, senza inviarlo. */
    public EmbedBuilder preview(Member administrator, WelcomeFeature feature)
            throws ConfigurationException, SQLException {
        requireMessageFeature(feature);
        GuildConfig config = settings(administrator);
        return WelcomeEmbeds.message(feature,
                feature == WelcomeFeature.WELCOME ? config.welcomeMsg() : config.goodbyeMsg(),
                administrator.getGuild(), administrator.getUser());
    }

    /** Motivi per cui le funzioni attive non funzionerebbero. */
    public List<String> problems(Member administrator) throws ConfigurationException, SQLException {
        GuildConfig config = settings(administrator);
        Guild guild = administrator.getGuild();
        List<String> problems = new ArrayList<>();
        for (WelcomeFeature feature : WelcomeFeature.values()) {
            if (!config.enabled(feature)) continue;
            String problem = feature == WelcomeFeature.AUTOROLE
                    ? roleProblem(guild, findRole(guild, config.autoroleId()))
                    : channelProblem(guild, config.target(feature));
            if (problem != null) problems.add("**" + feature.label + "**: " + problem);
        }
        return problems;
    }

    // ---- Controlli ----

    private static void requireMessageFeature(WelcomeFeature feature) throws ConfigurationException {
        if (feature == WelcomeFeature.AUTOROLE) {
            throw new ConfigurationException("L'autorole non ha un canale o un messaggio.");
        }
    }

    private void requireAssignableBy(Member administrator, Role role) throws ConfigurationException {
        refuseIf(roleProblem(administrator.getGuild(), role));
        if (!administrator.canInteract(role)) {
            throw new ConfigurationException("Il ruolo deve essere inferiore al tuo ruolo più alto.");
        }
    }

    private static void refuseIf(String problem) throws ConfigurationException {
        if (problem != null) throw new ConfigurationException(problem);
    }

    /** @return null se il bot può scrivere nel canale */
    private static String channelProblem(Guild guild, String channelId) {
        GuildMessageChannel channel = channelId == null ? null
                : guild.getChannelById(GuildMessageChannel.class, channelId);
        if (channel == null) return "Il canale configurato non esiste più.";
        List<String> missing = EventLogService.missingPermissions(guild, channel);
        return missing.isEmpty() ? null
                : "In quel canale al bot mancano i permessi: " + String.join(", ", missing) + ".";
    }

    /** @return null se il bot può assegnare il ruolo ai nuovi membri */
    private String roleProblem(Guild guild, Role role) {
        if (role == null) return "Il ruolo configurato non esiste più.";
        if (!guild.getSelfMember().hasPermission(Permission.MANAGE_ROLES)) {
            return "Al bot manca il permesso Gestisci ruoli.";
        }
        if (!panelService.canManageRole(guild, role)) {
            return "Il bot non può assegnare questo ruolo: deve essere inferiore al ruolo del bot "
                    + "e non gestito da un'integrazione.";
        }
        if (!Collections.disjoint(role.getPermissions(), STAFF_PERMISSIONS)) {
            return "Il ruolo ha permessi amministrativi o di moderazione: non può essere dato a chiunque entri.";
        }
        return null;
    }

    private static Role findRole(Guild guild, String roleId) {
        return roleId == null ? null : guild.getRoleById(roleId);
    }
}
