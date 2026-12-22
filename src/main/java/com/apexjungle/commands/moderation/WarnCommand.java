package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class WarnCommand extends ModerationCommand {

    public WarnCommand() { super(Permission.MODERATE_MEMBERS); }

    @Override public String name() { return "warn"; }
    @Override public String description() { return "Assegna un warning a un utente"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(userOption("Utente da avvisare", true), reasonOption());
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        confirm(event, "Warning registrato", "Utente: " + target.getAsMention(),
                service().warn(moderator, target, reason(event)));
    }
}
