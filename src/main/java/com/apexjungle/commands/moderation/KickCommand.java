package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class KickCommand extends ModerationCommand {

    public KickCommand() { super(Permission.KICK_MEMBERS); }

    @Override public String name() { return "kick"; }
    @Override public String description() { return "Espelle un utente dal server"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(userOption("Utente da espellere", true), reasonOption());
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        confirm(event, "Utente espulso", "Utente: " + target.getAsMention(),
                service().kick(moderator, target, reason(event)));
    }
}
