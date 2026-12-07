package com.discordbotv2.commands.tickets;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.services.TicketService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public class TicketCloseCommand extends AbstractCommand {

    private final TicketService ticketService = new TicketService();

    @Override public String name() { return "close"; }
    @Override public String description() { return "Chiude il ticket corrente e salva il transcript (solo staff)"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        Member member = event.getMember();
        if (member == null) { error(event, "Errore: membro non trovato."); return; }

        // Verifica ruolo staff
        String staffRoleId = Bot.get().config().bot().staffRoleId();
        boolean isStaff = (staffRoleId != null && !staffRoleId.isBlank() &&
                member.getRoles().stream().anyMatch(r -> r.getId().equals(staffRoleId)));
        boolean isAdmin = member.hasPermission(Permission.ADMINISTRATOR);

        if (!isStaff && !isAdmin) {
            error(event, "Non hai i permessi per chiudere questo ticket.");
            return;
        }

        if (!(event.getChannel() instanceof TextChannel channel)) {
            error(event, "Comando disponibile solo nei canali testuali.");
            return;
        }

        if (!ticketService.isOpenTicketChannel(channel)) {
            error(event, "Questo comando va usato nei canali ticket.");
            return;
        }

        // Determina la categoria dal DB o dal canale Discord
        TicketService.CategoryType type = ticketService.resolveType(channel);

        event.deferReply(false).queue();

        // Genera transcript + log + aggiorna DB
        if (!ticketService.closeTicket(event.getGuild(), channel, event.getUser(), type)) {
            event.getHook().sendMessage("❌ Il transcript non è stato salvato o la chiusura non è riuscita. Il canale resta aperto; contatta un admin.")
                    .queue();
            return;
        }

        event.getHook().sendMessage("✅ Ticket chiuso. Il canale verrà eliminato tra 5 secondi.").queue();

        // Cancella il canale dopo 5 secondi
        ticketService.scheduleDelete(channel, 5);
    }
}