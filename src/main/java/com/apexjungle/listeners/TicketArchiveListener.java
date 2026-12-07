package com.apexjungle.listeners;

import com.apexjungle.Bot;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class TicketArchiveListener extends ListenerAdapter {
    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (!event.isFromGuild()) return;
        if (event.getAuthor().isBot()) return;
        if (!TicketService.getConfiguredArchiveEnabled(event.getGuild().getId())) return;

        try {
            var ticket = Bot.get().tickets().findByChannel(event.getChannel().getId());
            if (ticket.isEmpty() || !"open".equalsIgnoreCase(ticket.get().status())) return;
            Bot.get().tickets().addMessage(ticket.get().id(), event.getAuthor().getId(),
                    event.getMessage().getContentDisplay());
            Bot.get().tickets().touch(event.getChannel().getId());
        } catch (Exception ignored) {
            // L'archivio non deve impedire il normale funzionamento del ticket.
        }
    }
}
