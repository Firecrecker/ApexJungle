package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketMoveCommand extends AbstractCommand {
    private final TicketService ticketService = new TicketService();
    @Override public String name() { return "move"; }
    @Override public String description() { return "Sposta il ticket in un'altra categoria"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "categoria",
                        "Chiave della categoria ticket (es. supporto_generale)", true);
    }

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
        String key = event.getOption("categoria").getAsString();
        TicketService.CategoryType type = java.util.Arrays.stream(TicketService.CategoryType.values())
                .filter(item -> item.key.equals(key))
                .findFirst().orElse(null);
        event.deferReply(true).queue();
        boolean moved;
        if (type != null) {
            moved = ticketService.moveTicket(channel, type);
        } else {
            moved = ticketService.moveCustomTicket(channel, key);
        }
        if (!moved) {
            error(event, "Impossibile spostare il ticket."); return;
        }
        success(event, "Ticket spostato nella categoria `" + key + "`.");
    }
}
