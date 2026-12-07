package com.apexjungle.commands.tickets;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketTagCommand extends AbstractCommand {
    @Override public String name() { return "tag"; }
    @Override public String description() { return "Invia un messaggio rapido configurato"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "name", "Nome della tag", true)
                .addOption(OptionType.STRING, "content", "Contenuto da salvare (vuoto per inviare)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        String name = event.getOption("name").getAsString();
        var contentOption = event.getOption("content");
        try {
            if (contentOption != null) {
                if (!TicketService.isStaff(event.getMember())) {
                    error(event, "Solo lo staff può creare o modificare le tag."); return;
                }
                Bot.get().tickets().setTag(event.getGuild().getId(), name,
                        contentOption.getAsString());
                success(event, "Tag `" + name + "` salvata.");
                return;
            }
            var tag = Bot.get().tickets().getTag(event.getGuild().getId(), name);
            if (tag.isEmpty()) {
                error(event, "Tag `" + name + "` non trovata."); return;
            }
            event.reply(tag.get()).queue();
        } catch (Exception error) {
            error(event, "Impossibile usare la tag.");
        }
    }
}
