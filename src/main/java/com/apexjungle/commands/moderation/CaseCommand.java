package com.apexjungle.commands.moderation;

import com.apexjungle.database.model.ModerationCase;
import com.apexjungle.services.ModerationEmbeds;
import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;

public class CaseCommand extends ModerationCommand {

    public CaseCommand() { super(Permission.MODERATE_MEMBERS); }

    @Override public String name() { return "case"; }
    @Override public String description() { return "Mostra i dettagli di un case di moderazione"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(
                new OptionData(OptionType.INTEGER, "id", "Numero del case", true).setMinValue(1));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        long id = event.getOption("id", OptionMapping::getAsLong);
        ModerationCase found = service().findCase(moderator, id)
                .orElseThrow(() -> new ModerationException("Case #" + id + " non trovato in questo server."));
        replyEphemeral(event, ModerationEmbeds.caseEmbed(found));
    }
}
