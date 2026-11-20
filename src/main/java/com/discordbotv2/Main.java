package com.discordbotv2;

import com.discordbotv2.commands.CommandManager;
import com.discordbotv2.commands.embed.EmbedAddButtonCommand;
import com.discordbotv2.commands.embed.EmbedButtonsCommand;
import com.discordbotv2.commands.embed.EmbedCreateCommand;
import com.discordbotv2.commands.embed.EmbedDeleteCommand;
import com.discordbotv2.commands.embed.EmbedEditCommand;
import com.discordbotv2.commands.embed.EmbedListCommand;
import com.discordbotv2.commands.embed.EmbedRemoveButtonCommand;
import com.discordbotv2.commands.embed.EmbedSendCommand;
import com.discordbotv2.commands.info.CandidatureCommand;
import com.discordbotv2.commands.info.MinecraftCommand;
import com.discordbotv2.commands.info.RegolamentoMcCommand;
import com.discordbotv2.commands.music.PlayCommand;
import com.discordbotv2.commands.music.QueueCommand;
import com.discordbotv2.commands.music.SkipCommand;
import com.discordbotv2.commands.music.StopCommand;
import com.discordbotv2.commands.tickets.TicketCloseCommand;
import com.discordbotv2.commands.tickets.TicketPanelCommand;
import com.discordbotv2.commands.panels.SetupColorPanelCommand;
import com.discordbotv2.commands.panels.SetupGamesPanelCommand;
import com.discordbotv2.config.Config;
import com.discordbotv2.listeners.ReadyListener;
import com.discordbotv2.listeners.SlashCommandListener;
import com.discordbotv2.listeners.TicketButtonListener;
import com.discordbotv2.listeners.TicketModalListener;
import com.discordbotv2.listeners.TicketSelectListener;
import com.discordbotv2.listeners.RolePanelListener;
import dev.arbjerg.lavalink.libraries.jda.JDAVoiceUpdateListener;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.TimeZone;

public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private Main() {}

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

            // ---- Embed ----
            cmdManager.register(new EmbedCreateCommand());
            cmdManager.register(new EmbedListCommand());
            cmdManager.register(new EmbedSendCommand());
            cmdManager.register(new EmbedEditCommand());
            cmdManager.register(new EmbedDeleteCommand());
            cmdManager.register(new EmbedAddButtonCommand());
            cmdManager.register(new EmbedRemoveButtonCommand());
            cmdManager.register(new EmbedButtonsCommand());

            // ---- Info (DiscordBotV2) ----
            cmdManager.register(new RegolamentoMcCommand());
            cmdManager.register(new MinecraftCommand());
            cmdManager.register(new CandidatureCommand());
            cmdManager.register(new SetupColorPanelCommand());
            cmdManager.register(new SetupGamesPanelCommand());

            // ---- Musica ----
            cmdManager.register(new PlayCommand());
            cmdManager.register(new QueueCommand());
            cmdManager.register(new SkipCommand());
            cmdManager.register(new StopCommand());

            log.info("Comandi registrati in memoria: {}", cmdManager.getCommands().size());

            EnumSet<GatewayIntent> intents = EnumSet.of(
                    GatewayIntent.GUILD_MEMBERS,
                    GatewayIntent.GUILD_MESSAGES,
                    GatewayIntent.GUILD_VOICE_STATES,
                    GatewayIntent.MESSAGE_CONTENT,
                    GatewayIntent.GUILD_MESSAGE_REACTIONS,
                    GatewayIntent.DIRECT_MESSAGES,
                    GatewayIntent.GUILD_MODERATION
            );

            JDABuilder jdaBuilder = JDABuilder.create(config.bot().token(), intents)
                    .addEventListeners(
                            new ReadyListener(),
                            new SlashCommandListener(cmdManager),
                            new TicketSelectListener(),
                            new TicketModalListener(),
                            new TicketButtonListener(),
                            new RolePanelListener()
                    );
            if (Bot.get().music().client() != null) {
                jdaBuilder.setVoiceDispatchInterceptor(
                        new JDAVoiceUpdateListener(Bot.get().music().client()));
            } else {
                log.warn("Comandi musica disabilitati finché il nodo Lavalink non è configurato.");
            }

            JDA jda = jdaBuilder.build();

            jda.awaitReady();
            Bot.get().setJda(jda);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Ricevuto segnale di shutdown...");
                Bot.get().shutdown();
            }, "DiscordBotV2-shutdown"));

            log.info("DiscordBotV2 Bot avviato con successo");

        } catch (Exception e) {
            log.error("Errore fatale durante l'avvio", e);
            System.exit(1);
        }
    }
}