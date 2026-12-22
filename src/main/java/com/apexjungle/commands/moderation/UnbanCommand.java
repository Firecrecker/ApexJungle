package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class UnbanCommand extends ModerationCommand {

    public UnbanCommand() { super(Permission.BAN_MEMBERS); }

    @Override public String name() { return "unban"; }
    @Override public String description() { return "Revoca il ban di un utente"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(userOption("Utente da riammettere (incolla il suo ID)", true));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        confirm(event, "Ban revocato", "Utente: " + target.getAsMention(),
                service().unban(moderator, target));
    }
}
