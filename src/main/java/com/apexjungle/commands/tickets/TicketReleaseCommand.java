package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public class TicketReleaseCommand extends AbstractCommand {
    private final TicketService ticketService = new TicketService();
    @Override public String name() { return "release"; }
    @Override public String description() { return "Rilascia il ticket allo staff"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        if (!TicketService.isStaff(event.getMember())) {
            error(event, "Solo lo staff può usare questo comando."); return;
        }
        if (!(event.getChannel() instanceof TextChannel channel) || !ticketService.isOpenTicketChannel(channel)) {
            error(event, "Usa questo comando dentro un ticket aperto."); return;
        }
        if (!ticketService.releaseTicket(channel)) {
            error(event, "Impossibile rilasciare il ticket."); return;
        }
        success(event, "Ticket rilasciato allo staff.");
    }
}
