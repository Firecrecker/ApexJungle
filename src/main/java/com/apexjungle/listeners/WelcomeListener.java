package com.apexjungle.listeners;

import com.apexjungle.commands.welcome.WelcomeCommand;
import com.apexjungle.database.model.WelcomeFeature;
import com.apexjungle.services.ConfigurationException;
import com.apexjungle.services.WelcomeEmbeds;
import com.apexjungle.services.WelcomeService;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.member.update.GuildMemberUpdatePendingEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;

public class WelcomeListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(WelcomeListener.class);

    private final WelcomeService welcome;

    public WelcomeListener(WelcomeService welcome) {
        this.welcome = welcome;
    }

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent event) {
        welcome.memberJoined(event.getMember());
    }

    @Override
    public void onGuildMemberUpdatePending(GuildMemberUpdatePendingEvent event) {
        welcome.memberAccepted(event.getMember());
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        welcome.memberLeft(event.getGuild(), event.getUser());
    }

    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        if (!event.getModalId().startsWith(WelcomeCommand.MODAL_PREFIX)) return;
        if (event.getGuild() == null || event.getMember() == null) {
            event.reply("❌ Disponibile solo nei server.").setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue();
        try {
            WelcomeFeature type = WelcomeFeature.valueOf(
                    event.getModalId().substring(WelcomeCommand.MODAL_PREFIX.length()));
            ModalMapping text = event.getValue(WelcomeCommand.MODAL_INPUT);
            welcome.setMessage(event.getMember(), type, text == null ? null : text.getAsString());
            String note = welcome.settings(event.getMember()).enabled(type) ? "Ecco l'anteprima."
                    : "Ecco l'anteprima. La funzione è disattivata: usa `/welcome canale` per attivarla.";
            event.getHook().sendMessageEmbeds(
                    WelcomeEmbeds.confirmation("Messaggio salvato").setDescription(note).build(),
                    welcome.preview(event.getMember(), type).build()).setEphemeral(true).queue();
        } catch (ConfigurationException refused) {
            fail(event, refused.getMessage());
        } catch (SQLException databaseError) {
            log.error("Errore database nel salvataggio del messaggio di benvenuto", databaseError);
            fail(event, "Errore del database: controlla il messaggio con `/welcome test`.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto nel messaggio di benvenuto", unexpected);
            fail(event, "Errore imprevisto. Controlla i log del bot.");
        }
    }

    private static void fail(ModalInteractionEvent event, String message) {
        event.getHook().sendMessage("❌ " + message).setEphemeral(true).queue();
    }
}
