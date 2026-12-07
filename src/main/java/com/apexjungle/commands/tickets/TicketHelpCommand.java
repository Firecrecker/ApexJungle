package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public class TicketHelpCommand extends AbstractCommand {
    @Override public String name() { return "ticket-help"; }
    @Override public String description() { return "Mostra i comandi ticket disponibili"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        success(event, """
                **Ticket**
                `/new` apre un ticket
                `/claim` / `/release` / `/transfer` / `/move`
                `/add` / `/remove`
                `/topic` / `/priority`
                `/tickets` / `/transcript` / `/close`
                """);
    }
}
