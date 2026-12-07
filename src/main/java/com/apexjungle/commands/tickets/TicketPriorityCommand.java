package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketPriorityCommand extends AbstractCommand {
    @Override public String name() { return "priority"; }
    @Override public String description() { return "Imposta la priorità del ticket"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOptions(new OptionData(OptionType.STRING, "priority",
                                "Priorità del ticket", true)
                        .addChoice("🔴 High", "high")
                        .addChoice("🟠 Medium", "medium")
                        .addChoice("🟢 Low", "low"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!(event.getChannel() instanceof TextChannel channel)
                || !new TicketService().isOpenTicketChannel(channel)) {
            error(event, "Usa questo comando dentro un ticket."); return;
        }
        String priority = event.getOption("priority").getAsString();
        if (!new TicketService().setTicketPriority(channel, priority)) {
            error(event, "Impossibile impostare la priorità."); return;
        }
        success(event, "Priorità aggiornata.");
    }
}
