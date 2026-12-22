package com.apexjungle.commands.moderation;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.ModerationEmbeds;
import com.apexjungle.services.ModerationService;
import com.apexjungle.services.ModerationService.ModerationException;
import com.apexjungle.services.ModerationService.Outcome;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;

/** Flusso comune: controllo permessi, risposta differita ephemeral e gestione degli errori. */
abstract class ModerationCommand extends AbstractCommand {

    private static final Logger log = LoggerFactory.getLogger(ModerationCommand.class);

    private final Permission permission;

    ModerationCommand(Permission permission) {
        this.permission = permission;
    }

    @Override public final String category() { return "Moderazione"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setGuildOnly(true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(permission));
    }

    @Override
    public final void execute(SlashCommandInteractionEvent event) {
        Member moderator = event.getMember();
        if (event.getGuild() == null || moderator == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        if (!isAllowed(event, moderator)) {
            error(event, "Non hai i permessi necessari per questo comando."); return;
        }
        event.deferReply(true).queue();
        try {
            run(event, moderator);
        } catch (ModerationException refused) {
            error(event, refused.getMessage());
        } catch (SQLException databaseError) {
            log.error("Errore database in /{}", name(), databaseError);
            error(event, "Errore del database: operazione non completata.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto in /{}", name(), unexpected);
            error(event, "Errore imprevisto. Controlla i log del bot.");
        }
    }

    boolean isAllowed(SlashCommandInteractionEvent event, Member moderator) {
        return moderator.hasPermission(permission);
    }

    abstract void run(SlashCommandInteractionEvent event, Member moderator)
            throws ModerationException, SQLException;

    static ModerationService service() {
        return Bot.get().moderation();
    }

    static OptionData userOption(String description, boolean required) {
        return new OptionData(OptionType.USER, "utente", description, required);
    }

    static OptionData reasonOption() {
        return new OptionData(OptionType.STRING, "motivo", "Motivo dell'azione")
                .setMaxLength(ModerationService.MAX_REASON_LENGTH);
    }

    static User user(SlashCommandInteractionEvent event) {
        return event.getOption("utente", OptionMapping::getAsUser);
    }

    static String reason(SlashCommandInteractionEvent event) {
        return event.getOption("motivo", OptionMapping::getAsString);
    }

    void confirm(SlashCommandInteractionEvent event, String title, String details, Outcome outcome) {
        String text = details + "\nCase: **#" + outcome.moderationCase().id() + "**" + switch (outcome.logResult()) {
            case SENT -> "";
            case NOT_CONFIGURED -> "\n\n⚠️ Log non inviato: nessun canale impostato. "
                    + "Un amministratore può usare `/modconfig canale`.";
            case FAILED -> "\n\n⚠️ Log non inviato: verifica che il canale configurato esista "
                    + "e che il bot possa scriverci.";
        };
        replyEphemeral(event, ModerationEmbeds.confirmation(title).setDescription(text));
    }
}
