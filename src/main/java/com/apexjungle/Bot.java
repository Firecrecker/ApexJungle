package com.apexjungle;

import com.apexjungle.commands.CommandManager;
import com.apexjungle.config.Config;
import com.apexjungle.database.Database;
import com.apexjungle.database.dao.AiSettingsDAO;
import com.apexjungle.database.dao.EmbedDAO;
import com.apexjungle.database.dao.EventLogDAO;
import com.apexjungle.database.dao.GiveawayDAO;
import com.apexjungle.database.dao.GuildDAO;
import com.apexjungle.database.dao.ModerationCaseDAO;
import com.apexjungle.database.dao.TicketDAO;
import com.apexjungle.database.dao.WarningDAO;
import com.apexjungle.panels.PanelRepository;
import com.apexjungle.panels.PanelService;
import com.apexjungle.services.AiClient;
import com.apexjungle.services.AiService;
import com.apexjungle.services.EventLogService;
import com.apexjungle.services.GiveawayService;
import com.apexjungle.services.MessageCache;
import com.apexjungle.services.ModerationService;
import com.apexjungle.services.TicketChannelFilter;
import com.apexjungle.services.TicketService;
import com.apexjungle.services.WelcomeService;
import net.dv8tion.jda.api.JDA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Singleton che mantiene i riferimenti globali del bot: configurazione,
 * database, DAO, CommandManager e istanza JDA.
 */
public final class Bot {

    private static final Logger log = LoggerFactory.getLogger(Bot.class);
    private static Bot instance;

    private final Config config;
    private final Database database;

    private final GuildDAO guildDAO;
    private final TicketDAO ticketDAO;
    private final EmbedDAO embedDAO;
    private final PanelRepository panelRepository;
    private final ModerationService moderationService;
    private final EventLogService eventLogService;
    private final WelcomeService welcomeService;
    private final GiveawayService giveawayService;
    private final AiService aiService;
    private final CommandManager commandManager;

    private JDA jda;

    private Bot(Config config, Database database) {
        this.config = config;
        this.database = database;
        this.guildDAO = new GuildDAO(database.getDataSource());
        this.ticketDAO = new TicketDAO(database.getDataSource());
        this.embedDAO = new EmbedDAO(database.getDataSource());
        this.panelRepository = new PanelRepository(database.getDataSource());
        WarningDAO warningDAO = new WarningDAO(database.getDataSource());
        MessageCache messageCache = new MessageCache();
        this.moderationService = new ModerationService(guildDAO, warningDAO,
                new ModerationCaseDAO(database.getDataSource(), warningDAO), messageCache);
        TicketChannelFilter ticketChannels = new TicketChannelFilter(ticketDAO,
                channel -> new TicketService().isOpenTicketChannel(channel));
        this.eventLogService = new EventLogService(new EventLogDAO(database.getDataSource()), messageCache,
                ticketChannels);
        this.welcomeService = new WelcomeService(guildDAO, new PanelService());
        this.giveawayService = new GiveawayService(new GiveawayDAO(database.getDataSource()));
        this.aiService = new AiService(new AiSettingsDAO(database.getDataSource()),
                new AiClient(config.bot().aiBaseUrl(), config.bot().aiApiKey(), config.bot().aiModel()),
                ticketChannels);
        this.commandManager = new CommandManager();
    }

    public static synchronized void init(Config config) throws SQLException, IOException {
        if (instance != null) throw new IllegalStateException("Bot già inizializzato");
        Database db = new Database(config.bot().databasePath());
        instance = new Bot(config, db);
        log.info("Bot inizializzato (database={})", config.bot().databasePath());
    }

    public static Bot get() {
        if (instance == null) throw new IllegalStateException("Bot non inizializzato");
        return instance;
    }

    public void setJda(JDA jda) { this.jda = jda; }
    public JDA jda() { return jda; }
    public Config config() { return config; }
    public Database database() { return database; }

    public GuildDAO guilds() { return guildDAO; }
    public TicketDAO tickets() { return ticketDAO; }
    public EmbedDAO embeds() { return embedDAO; }
    public PanelRepository panels() { return panelRepository; }
    public ModerationService moderation() { return moderationService; }
    public EventLogService eventLog() { return eventLogService; }
    public WelcomeService welcome() { return welcomeService; }
    public GiveawayService giveaways() { return giveawayService; }
    public AiService ai() { return aiService; }

    public CommandManager commandManager() { return commandManager; }

    public void shutdown() {
        // Prima di chiudere JDA e database: un'estrazione in corso deve poter terminare.
        giveawayService.stop();
        try {
            if (jda != null) jda.shutdown();
        } catch (Exception e) {
            log.warn("Errore durante lo shutdown di JDA", e);
        }
        try {
            database.close();
        } catch (Exception e) {
            log.warn("Errore chiusura database", e);
        }
        log.info("Bot spento correttamente");
    }
}