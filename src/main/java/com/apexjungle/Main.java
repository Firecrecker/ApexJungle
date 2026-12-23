package com.apexjungle;

import com.apexjungle.commands.CommandManager;
import com.apexjungle.commands.embed.EmbedAddButtonCommand;
import com.apexjungle.commands.embed.EmbedButtonsCommand;
import com.apexjungle.commands.embed.EmbedCreateCommand;
import com.apexjungle.commands.embed.EmbedDeleteCommand;
import com.apexjungle.commands.embed.EmbedEditCommand;
import com.apexjungle.commands.embed.EmbedListCommand;
import com.apexjungle.commands.embed.EmbedRemoveButtonCommand;
import com.apexjungle.commands.embed.EmbedSendCommand;
import com.apexjungle.commands.ai.AiCommand;
import com.apexjungle.commands.giveaway.GiveawayCommand;
import com.apexjungle.commands.logging.LogConfigCommand;
import com.apexjungle.commands.moderation.BanCommand;
import com.apexjungle.commands.moderation.CaseCommand;
import com.apexjungle.commands.moderation.ClearWarnsCommand;
import com.apexjungle.commands.moderation.KickCommand;
import com.apexjungle.commands.moderation.ModConfigCommand;
import com.apexjungle.commands.moderation.ModLogsCommand;
import com.apexjungle.commands.moderation.PurgeCommand;
import com.apexjungle.commands.moderation.TimeoutCommand;
import com.apexjungle.commands.moderation.UnbanCommand;
import com.apexjungle.commands.moderation.WarnCommand;
import com.apexjungle.commands.moderation.WarningsCommand;
import com.apexjungle.commands.tickets.TicketCloseCommand;
import com.apexjungle.commands.tickets.TicketPanelCommand;
import com.apexjungle.commands.tickets.TicketClaimCommand;
import com.apexjungle.commands.tickets.TicketReleaseCommand;
import com.apexjungle.commands.tickets.TicketTransferCommand;
import com.apexjungle.commands.tickets.TicketMoveCommand;
import com.apexjungle.commands.tickets.TicketTranscriptCommand;
import com.apexjungle.commands.tickets.NewTicketCommand;
import com.apexjungle.commands.tickets.TicketAddCommand;
import com.apexjungle.commands.tickets.TicketRemoveCommand;
import com.apexjungle.commands.tickets.TicketTopicCommand;
import com.apexjungle.commands.tickets.TicketPriorityCommand;
import com.apexjungle.commands.tickets.TicketsListCommand;
import com.apexjungle.commands.tickets.TicketHelpCommand;
import com.apexjungle.commands.tickets.TicketTagCommand;
import com.apexjungle.commands.tickets.ForceCloseTicketCommand;
import com.apexjungle.commands.tickets.TicketConfigCommand;
import com.apexjungle.commands.panels.SetupColorPanelCommand;
import com.apexjungle.commands.panels.SetupGamesPanelCommand;
import com.apexjungle.commands.welcome.WelcomeCommand;
import com.apexjungle.config.Config;
import com.apexjungle.listeners.ReadyListener;
import com.apexjungle.listeners.SlashCommandListener;
import com.apexjungle.listeners.TicketButtonListener;
import com.apexjungle.listeners.TicketModalListener;
import com.apexjungle.listeners.TicketSelectListener;
import com.apexjungle.listeners.RolePanelListener;
import com.apexjungle.listeners.TicketDmListener;
import com.apexjungle.listeners.TicketArchiveListener;
import com.apexjungle.listeners.TicketContextListener;
import com.apexjungle.listeners.MemberLogListener;
import com.apexjungle.listeners.MessageLogListener;
import com.apexjungle.listeners.WelcomeListener;
import com.apexjungle.listeners.GiveawayListener;
import com.apexjungle.listeners.AiListener;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.ChunkingFilter;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private static final int EVENT_THREADS = 16;

    private Main() {}

    /**
     * Gli handler attendono database e API Discord: fuori dal thread del gateway
     * un'azione lenta non ferma gli altri eventi.
     */
    private static ExecutorService createEventPool() {
        AtomicInteger counter = new AtomicInteger();
        return Executors.newFixedThreadPool(EVENT_THREADS,
                task -> new Thread(task, "ApexJungle-event-" + counter.incrementAndGet()));
    }

    public static void main(String[] args) {
        try {
            Config config = Config.load();
            TimeZone.setDefault(TimeZone.getTimeZone(config.bot().timezone()));

            Bot.init(config);
            log.info("Database e DAO pronti");

            CommandManager cmdManager = Bot.get().commandManager();

            // ---- Ticket ----
            cmdManager.register(new TicketPanelCommand());
            cmdManager.register(new TicketCloseCommand());
            cmdManager.register(new TicketClaimCommand());
            cmdManager.register(new TicketReleaseCommand());
            cmdManager.register(new TicketTransferCommand());
            cmdManager.register(new TicketMoveCommand());
            cmdManager.register(new TicketTranscriptCommand());
            cmdManager.register(new NewTicketCommand());
            cmdManager.register(new TicketAddCommand());
            cmdManager.register(new TicketRemoveCommand());
            cmdManager.register(new TicketTopicCommand());
            cmdManager.register(new TicketPriorityCommand());
            cmdManager.register(new TicketsListCommand());
            cmdManager.register(new TicketHelpCommand());
            cmdManager.register(new TicketTagCommand());
            cmdManager.register(new ForceCloseTicketCommand());
            cmdManager.register(new TicketConfigCommand());

            // ---- Embed ----
            cmdManager.register(new EmbedCreateCommand());
            cmdManager.register(new EmbedListCommand());
            cmdManager.register(new EmbedSendCommand());
            cmdManager.register(new EmbedEditCommand());
            cmdManager.register(new EmbedDeleteCommand());
            cmdManager.register(new EmbedAddButtonCommand());
            cmdManager.register(new EmbedRemoveButtonCommand());
            cmdManager.register(new EmbedButtonsCommand());

            // ---- Moderazione ----
            cmdManager.register(new WarnCommand());
            cmdManager.register(new WarningsCommand());
            cmdManager.register(new ClearWarnsCommand());
            cmdManager.register(new TimeoutCommand());
            cmdManager.register(new KickCommand());
            cmdManager.register(new BanCommand());
            cmdManager.register(new UnbanCommand());
            cmdManager.register(new PurgeCommand());
            cmdManager.register(new ModLogsCommand());
            cmdManager.register(new CaseCommand());
            cmdManager.register(new ModConfigCommand());

            // ---- Logging ----
            cmdManager.register(new LogConfigCommand());

            // ---- Benvenuto e autorole ----
            cmdManager.register(new WelcomeCommand());

            // ---- Giveaway ----
            cmdManager.register(new GiveawayCommand());

            // ---- IA ----
            cmdManager.register(new AiCommand());

            // ---- Pannelli ruolo ----
            cmdManager.register(new SetupColorPanelCommand());
            cmdManager.register(new SetupGamesPanelCommand());

            log.info("Comandi registrati in memoria: {}", cmdManager.getCommands().size());

            EnumSet<GatewayIntent> intents = EnumSet.of(
                    GatewayIntent.GUILD_MESSAGES,
                    GatewayIntent.MESSAGE_CONTENT,
                    GatewayIntent.DIRECT_MESSAGES,
                    // Log eventi: ingressi e uscite, registro di controllo, canali vocali.
                    GatewayIntent.GUILD_MEMBERS,
                    GatewayIntent.GUILD_MODERATION,
                    GatewayIntent.GUILD_VOICE_STATES
            );

            JDA jda = JDABuilder.create(config.bot().token(), intents)
                    .setEventPool(createEventPool(), true)
                    // Con GUILD_MEMBERS il valore predefinito caricherebbe tutti i membri all'avvio.
                    // I membri in attesa servono a riconoscere quando accettano le regole.
                    .setMemberCachePolicy(MemberCachePolicy.DEFAULT.or(MemberCachePolicy.PENDING))
                    .setChunkingFilter(ChunkingFilter.NONE)
                    // Un'eliminazione in blocco resta un solo evento.
                    .setBulkDeleteSplittingEnabled(false)
                    .addEventListeners(
                            new ReadyListener(),
                            new SlashCommandListener(cmdManager),
                            new TicketSelectListener(),
                            new TicketModalListener(),
                            new TicketButtonListener(),
                            new RolePanelListener(),
                            new TicketDmListener(),
                            new TicketArchiveListener(),
                            new TicketContextListener(),
                            new MessageLogListener(Bot.get().eventLog()),
                            new MemberLogListener(Bot.get().eventLog()),
                            new WelcomeListener(Bot.get().welcome()),
                            new GiveawayListener(Bot.get().giveaways()),
                            new AiListener(Bot.get().ai())
                    )
                    .build();

            jda.awaitReady();
            Bot.get().setJda(jda);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Ricevuto segnale di shutdown...");
                Bot.get().shutdown();
            }, "ApexJungle-shutdown"));

            log.info("ApexJungle Bot avviato con successo");

        } catch (Exception e) {
            log.error("Errore fatale durante l'avvio", e);
            System.exit(1);
        }
    }
}