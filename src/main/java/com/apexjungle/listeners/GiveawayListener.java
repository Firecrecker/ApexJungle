package com.apexjungle.listeners;

import com.apexjungle.services.GiveawayEmbeds;
import com.apexjungle.services.GiveawayService;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;

public class GiveawayListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(GiveawayListener.class);

    private final GiveawayService giveaways;

    public GiveawayListener(GiveawayService giveaways) {
        this.giveaways = giveaways;
    }

    @Override
    public void onReady(ReadyEvent event) {
        giveaways.start(event.getJDA());
    }

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        String componentId = event.getComponentId();
        boolean joining = componentId.startsWith(GiveawayEmbeds.JOIN_PREFIX);
        if (!joining && !componentId.startsWith(GiveawayEmbeds.LEAVE_PREFIX)) return;
        if (event.getGuild() == null) return;

        event.deferReply(true).queue();
        String id = componentId.substring(componentId.lastIndexOf(':') + 1);
        try {
            if (joining) join(event, id);
            else leave(event, id);
        } catch (SQLException databaseError) {
            log.error("Errore database nel giveaway {}", id, databaseError);
            reply(event, "❌ Errore del database: riprova tra poco.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto nel giveaway {}", id, unexpected);
            reply(event, "❌ Errore imprevisto: riprova tra poco.");
        }
    }

    private void join(ButtonInteractionEvent event, String id) throws SQLException {
        switch (giveaways.join(event.getGuild().getId(), event.getUser().getId(), Long.parseLong(id))) {
            case JOINED -> reply(event, "✅ Partecipi al giveaway. In bocca al lupo!");
            case ALREADY_JOINED -> event.getHook().sendMessage("Stai già partecipando.")
                    .setComponents(GiveawayEmbeds.leaveButton(id)).setEphemeral(true).queue();
            case CLOSED -> reply(event, "❌ Le iscrizioni a questo giveaway sono chiuse.");
        }
    }

    private void leave(ButtonInteractionEvent event, String id) throws SQLException {
        boolean left = giveaways.leave(event.getGuild().getId(), event.getUser().getId(), Long.parseLong(id));
        reply(event, left ? "✅ Non partecipi più al giveaway."
                : "❌ Non partecipi a questo giveaway, oppure le iscrizioni sono chiuse.");
    }

    private static void reply(ButtonInteractionEvent event, String message) {
        event.getHook().sendMessage(message).setEphemeral(true).queue();
    }
}
