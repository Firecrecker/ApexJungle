package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationEmbeds;
import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.sql.SQLException;

public class ModConfigCommand extends ModerationCommand {

    public ModConfigCommand() { super(Permission.ADMINISTRATOR); }

    @Override public String name() { return "modconfig"; }
    @Override public String description() { return "Configura il canale dei log di moderazione"; }

    @Override
    public SlashCommandData build() {
        return super.build().addSubcommands(
                new SubcommandData("canale", "Imposta il canale dei log di moderazione")
                        .addOptions(new OptionData(OptionType.CHANNEL, "canale", "Canale dei log", true)
                                .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS)),
                new SubcommandData("mostra", "Mostra il canale configurato"),
                new SubcommandData("disattiva", "Disattiva i log di moderazione"));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        switch (event.getSubcommandName()) {
            case "canale" -> {
                var channel = event.getOption("canale", OptionMapping::getAsChannel).asGuildMessageChannel();
                service().setLogChannel(moderator, channel);
                replyEphemeral(event, ModerationEmbeds.confirmation("Canale impostato")
                        .setDescription("I log di moderazione saranno inviati in " + channel.getAsMention() + "."));
            }
            case "mostra" -> replyEphemeral(event, ModerationEmbeds.info("Configurazione moderazione")
                    .setDescription(service().getLogChannelId(moderator)
                            .map(id -> "Canale dei log: <#" + id + ">")
                            .orElse("Nessun canale dei log impostato.")));
            case "disattiva" -> {
                service().setLogChannel(moderator, null);
                replyEphemeral(event, ModerationEmbeds.confirmation("Log disattivati")
                        .setDescription("I case continuano a essere salvati nel database."));
            }
            default -> throw new ModerationException("Sottocomando non riconosciuto.");
        }
    }
}
