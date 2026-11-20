package com.discordbotv2.listeners;

import com.discordbotv2.Bot;
import com.discordbotv2.config.BotConfig;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReadyListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(ReadyListener.class);

    @Override
    public void onReady(ReadyEvent event) {
        var jda = event.getJDA();
        jda.getPresence().setStatus(OnlineStatus.ONLINE);
        jda.getPresence().setActivity(Activity.playing("🌴 Sta giocando a moderare La Giungla 🚒🛡️"));

        log.info("Bot online come {} — {} server, {} utenti",
                jda.getSelfUser().getEffectiveName(),
                jda.getGuilds().size(),
                jda.getUsers().size());
        log.info("[BOT] Connessione Discord completata. Versione corrente: {}",
                BotConfig.BOT_VERSION);

        var cmdManager = Bot.get().commandManager();

        // Usa solo i comandi globali per evitare duplicati nei server.
        log.info("Pubblicazione comandi GLOBALI...");
        cmdManager.publishGlobal(jda);

        // Rimuovi le definizioni per-guild create dalle versioni precedenti del bot.
        for (Guild guild : jda.getGuilds()) {
            log.info("Rimozione comandi locali su guild: {} ({})", guild.getName(), guild.getId());
            cmdManager.clearGuildCommands(guild);
        }
    }
}