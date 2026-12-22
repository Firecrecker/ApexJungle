package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationEmbeds;
import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class ModLogsCommand extends ModerationCommand {

    public ModLogsCommand() { super(Permission.MODERATE_MEMBERS); }

    @Override public String name() { return "modlogs"; }
    @Override public String description() { return "Mostra lo storico di moderazione di un utente"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(userOption("Utente da controllare", true));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        replyEphemeral(event, ModerationEmbeds.historyEmbed(target.getId(),
                service().listCases(moderator, target, ModerationEmbeds.LIST_LIMIT),
                service().countCases(moderator, target)));
    }
}
