package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService.ModerationException;
import com.apexjungle.services.ModerationService.Outcome;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class ClearWarnsCommand extends ModerationCommand {

    public ClearWarnsCommand() { super(Permission.MODERATE_MEMBERS); }

    @Override public String name() { return "clearwarns"; }
    @Override public String description() { return "Revoca i warning attivi di un utente conservandone lo storico"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(userOption("Utente a cui revocare i warning", true));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        Outcome outcome = service().clearWarnings(moderator, target);
        confirm(event, "Warning revocati", "Utente: " + target.getAsMention()
                + "\nWarning revocati: **" + outcome.moderationCase().affectedCount()
                + "**\nI case originali restano consultabili con `/modlogs`.", outcome);
    }
}
