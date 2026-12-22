package com.apexjungle.commands.tickets;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketCloseCommand extends AbstractCommand {

    private final TicketService ticketService = new TicketService();

    @Override public String name() { return "close"; }
    @Override public String description() { return "Chiude il ticket corrente e salva il transcript (solo staff)"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "reason", "Motivo della chiusura", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        Member member = event.getMember();
        if (member == null) { error(event, "Errore: membro non trovato."); return; }

        // Verifica ruolo staff
        String staffRoleId = TicketService.getConfiguredStaffRoleId(event.getGuild().getId());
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
        TicketService.CloseResult result = ticketService.closeTicket(
                event.getGuild(), channel, event.getUser(), type);
        if (result == TicketService.CloseResult.ALREADY_CLOSING) {
            event.getHook().sendMessage("ℹ️ Il ticket è già in chiusura.").queue();
            return;
        }
        if (result == TicketService.CloseResult.FAILED) {
            event.getHook().sendMessage("❌ Il transcript non è stato salvato o la chiusura non è riuscita. Il canale resta aperto; contatta un admin.")
                    .queue();
            return;
        }
        String reason = event.getOption("reason") != null
                ? event.getOption("reason").getAsString()
                : "Nessun motivo specificato";
        try {
            Bot.get().tickets().closeWithReason(channel.getId(), event.getUser().getId(), reason);
        } catch (Exception ignored) {
            // Il ticket è già stato chiuso dal flusso transcript.
        }

        event.getHook().sendMessage("✅ Ticket chiuso. Il canale verrà eliminato tra 5 secondi.").queue();

        // Cancella il canale dopo 5 secondi
        ticketService.scheduleDelete(channel, 5);
    }
}