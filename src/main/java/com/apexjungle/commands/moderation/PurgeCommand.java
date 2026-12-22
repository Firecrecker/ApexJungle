package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService;
import com.apexjungle.services.ModerationService.ModerationException;
import com.apexjungle.services.ModerationService.Outcome;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class PurgeCommand extends ModerationCommand {

    public PurgeCommand() { super(Permission.MESSAGE_MANAGE); }

    @Override public String name() { return "purge"; }
    @Override public String description() { return "Elimina gli ultimi messaggi del canale"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(
                new OptionData(OptionType.INTEGER, "quantità", "Numero di messaggi, da 1 a 100", true)
                        .setRequiredRange(1, ModerationService.MAX_PURGE),
                userOption("Elimina solo i messaggi di questo utente", false));
    }

    @Override
    boolean isAllowed(SlashCommandInteractionEvent event, Member moderator) {
        return moderator.hasPermission(event.getGuildChannel(), Permission.MESSAGE_MANAGE);
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        int amount = event.getOption("quantità", OptionMapping::getAsInt);
        Outcome outcome = service().purge(moderator, event.getGuildChannel(), amount, user(event));
        int deleted = outcome.moderationCase().affectedCount();
        confirm(event, "Messaggi eliminati", "Eliminati: **" + deleted + "** su " + amount + " richiesti"
                + (deleted < amount
                ? "\nNon ho trovato altri messaggi eliminabili tra quelli recenti (massimo 14 giorni)." : ""),
                outcome);
    }
}
