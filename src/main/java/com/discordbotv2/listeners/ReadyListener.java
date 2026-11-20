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
        jda.getPresence().setActivity(Activity.playing("🌴 Moderare DiscordBotV2 🚒"));

        log.info("Bot online come {} — {} server, {} utenti",
                jda.getSelfUser().getEffectiveName(),
                jda.getGuilds().size(),
                jda.getUsers().size());
        log.info("[BOT] Connessione Discord completata. Versione corrente: {}",
                BotConfig.BOT_VERSION);

        var cmdManager = Bot.get().commandManager();

        // 1) Registrazione GLOBALE (per il badge {/} di Discord)
        log.info("Pubblicazione comandi GLOBALI...");
        cmdManager.publishGlobal(jda);

        // 2) Registrazione per-guild (istantanea)
        for (Guild guild : jda.getGuilds()) {
            log.info("Pubblicazione comandi su guild: {} ({})", guild.getName(), guild.getId());
            cmdManager.publishToGuild(guild);
        }
    }
}