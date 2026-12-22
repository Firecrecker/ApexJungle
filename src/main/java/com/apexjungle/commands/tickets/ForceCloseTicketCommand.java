package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class ForceCloseTicketCommand extends AbstractCommand {
    private final TicketService ticketService = new TicketService();
    @Override public String name() { return "force-close"; }
    @Override public String description() { return "Chiude immediatamente il ticket senza richiesta di conferma"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "reason", "Motivo della chiusura", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null
                || !TicketService.isStaff(event.getMember())) {
            error(event, "Solo lo staff può usare questo comando."); return;
        }
        if (!(event.getChannel() instanceof TextChannel channel)
                || !ticketService.isOpenTicketChannel(channel)) {
            error(event, "Usa questo comando dentro un ticket aperto."); return;
        }
        String reason = event.getOption("reason") != null
                ? event.getOption("reason").getAsString()
                : "Chiusura forzata";
        event.deferReply(true).queue();
        TicketService.CloseResult result = ticketService.closeTicket(event.getGuild(), channel,
                event.getUser(), ticketService.resolveType(channel));
        if (result == TicketService.CloseResult.ALREADY_CLOSING) {
            error(event, "Il ticket è già in chiusura."); return;
        }
        if (result == TicketService.CloseResult.FAILED) {
            error(event, "Transcript fallito: il ticket resta aperto."); return;
        }
        try {
            com.apexjungle.Bot.get().tickets().closeWithReason(
                    channel.getId(), event.getUser().getId(), reason);
        } catch (Exception ignored) {
            // Il ticket è già stato chiuso dal flusso transcript.
        }
        success(event, "Ticket chiuso forzatamente.");
        ticketService.scheduleDelete(channel, 5);
    }
}
