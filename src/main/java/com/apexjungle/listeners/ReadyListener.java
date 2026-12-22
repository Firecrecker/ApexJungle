package com.apexjungle.listeners;

import com.apexjungle.Bot;
import com.apexjungle.config.BotConfig;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ReadyListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(ReadyListener.class);

    @Override
    public void onReady(ReadyEvent event) {
        var jda = event.getJDA();
        jda.getPresence().setStatus(OnlineStatus.ONLINE);
        jda.getPresence().setActivity(Activity.watching("over the jungle 🌿"));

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
        scheduleInactiveTicketCheck(jda);
    }

    private void scheduleInactiveTicketCheck(net.dv8tion.jda.api.JDA jda) {
        Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ApexJungle-inactive-tickets");
            thread.setDaemon(true);
            return thread;
        }).scheduleWithFixedDelay(() -> {
            for (Guild guild : jda.getGuilds()) {
                try {
                    long hours = com.apexjungle.services.TicketService
                            .getConfiguredInactiveHours(guild.getId());
                    long cutoff = System.currentTimeMillis() / 1000L - hours * 3600L;
                    var tickets = Bot.get().tickets().findOpenTickets(guild.getId());
                    for (var ticket : tickets) {
                        var channel = guild.getTextChannelById(ticket.channelId());
                        if (channel == null) continue;
                        long lastActivity = ticket.createdAt();
                        var history = channel.getHistory().retrievePast(1).complete();
                        if (!history.isEmpty()) {
                            lastActivity = history.get(0).getTimeCreated().toEpochSecond();
                        }
                        if (lastActivity > cutoff) continue;
                        var service = new com.apexjungle.services.TicketService();
                        var type = service.resolveType(channel);
                        if (service.closeTicket(guild, channel, jda.getSelfUser(), type)
                                == com.apexjungle.services.TicketService.CloseResult.CLOSED) {
                            service.scheduleDelete(channel, 5);
                        }
                    }
                } catch (Exception error) {
                    log.warn("Errore controllo ticket inattivi su {}", guild.getId(), error);
                }
            }
        }, 1, 1, TimeUnit.HOURS);
    }
}