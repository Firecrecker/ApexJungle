package com.discordbotv2;

import com.discordbotv2.commands.CommandManager;
import com.discordbotv2.config.Config;
import com.discordbotv2.database.Database;
import com.discordbotv2.database.dao.EmbedDAO;
import com.discordbotv2.database.dao.GuildDAO;
import com.discordbotv2.database.dao.TicketDAO;
import com.discordbotv2.panels.PanelRepository;
import com.discordbotv2.services.music.MusicService;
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
    private final CommandManager commandManager;
    private final MusicService musicService;

    private JDA jda;

    private Bot(Config config, Database database) throws IOException {
        this.config = config;
        this.database = database;
        this.guildDAO = new GuildDAO(database.getDataSource());
        this.ticketDAO = new TicketDAO(database.getDataSource());
        this.embedDAO = new EmbedDAO(database.getDataSource());
        this.panelRepository = new PanelRepository(database.getDataSource());
        this.commandManager = new CommandManager();
        this.musicService = new MusicService(config.bot().musicDirectory());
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

    public CommandManager commandManager() { return commandManager; }
    public MusicService music() { return musicService; }

    public void shutdown() {
        try {
            musicService.shutdown();
        } catch (Exception e) {
            log.warn("Errore durante lo shutdown del player musicale", e);
        }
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