package com.discordbotv2.listeners;

import com.discordbotv2.Bot;
import com.discordbotv2.services.TicketService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class TicketButtonListener extends ListenerAdapter {

    private final TicketService ticketService = new TicketService();

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        if (!event.getComponentId().equals("ticket:close-button")) return;

        if (event.getGuild() == null) return;

        Member member = event.getMember();
        if (member == null) return;

        // Verifica ruolo staff o admin
        String staffRoleId = Bot.get().config().bot().staffRoleId();
        boolean isStaff = (staffRoleId != null && !staffRoleId.isBlank() &&
                member.getRoles().stream().anyMatch(r -> r.getId().equals(staffRoleId)));
        boolean isAdmin = member.hasPermission(Permission.ADMINISTRATOR);

        if (!isStaff && !isAdmin) {
            event.reply("❌ Non hai i permessi per chiudere il ticket.").setEphemeral(true).queue();
            return;
        }

        if (!(event.getChannel() instanceof TextChannel channel)) return;
        if (!ticketService.isOpenTicketChannel(channel)) {
            event.reply("❌ Questo bottone funziona solo nei canali ticket.").setEphemeral(true).queue();
            return;
        }

        event.deferReply(false).queue();

        TicketService.CategoryType type = ticketService.resolveType(channel);
        if (!ticketService.closeTicket(event.getGuild(), channel, event.getUser(), type)) {
            event.getHook().sendMessage("❌ Il transcript non è stato salvato o la chiusura non è riuscita. Il canale resta aperto; contatta un admin.")
                    .queue();
            return;
        }

        event.getHook().sendMessage("✅ Ticket chiuso. Il canale verrà eliminato tra 5 secondi.").queue();
        ticketService.scheduleDelete(channel, 5);
    }
}