package com.apexjungle.commands.tickets;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public class TicketsListCommand extends AbstractCommand {
    @Override public String name() { return "tickets"; }
    @Override public String description() { return "Elenca i ticket aperti di un membro"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        try {
            var open = Bot.get().tickets().findOpenTickets(event.getGuild().getId());
            var mine = open.stream()
                    .filter(ticket -> ticket.userId().equals(event.getUser().getId()))
                    .limit(20)
                    .map(ticket -> "`#" + ticket.channelId() + "` — " + ticket.category())
                    .toList();
            if (mine.isEmpty()) {
                success(event, "Non hai ticket aperti."); return;
            }
            success(event, "**I tuoi ticket aperti:**\n" + String.join("\n", mine));
        } catch (Exception error) {
            error(event, "Impossibile leggere i ticket.");
        }
    }
}
