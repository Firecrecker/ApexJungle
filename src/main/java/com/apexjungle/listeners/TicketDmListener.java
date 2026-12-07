package com.apexjungle.listeners;

import com.apexjungle.Bot;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;

public class TicketDmListener extends ListenerAdapter {
    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.isFromGuild() || event.getAuthor().isBot()) return;
        var guild = event.getJDA().getGuildCache().stream().findFirst().orElse(null);
        if (guild == null
                || !TicketService.getConfiguredDmEnabled(guild.getId())) return;

        StringSelectMenu menu = StringSelectMenu.create("ticket:select")
                .setPlaceholder("Scegli il tipo di ticket...")
                .addOption("Supporto Generale", "supporto_generale")
                .addOption("Report User", "report_user")
                .addOption("Supporto Minecraft", "supporto_minecraft")
                .addOption("Altro", "altro")
                .setMinValues(1)
                .setMaxValues(1)
                .build();

        event.getChannel().sendMessage(
                        "👋 Hai scelto ApexJungle per aprire un ticket.\nSeleziona una categoria:")
                .setComponents(ActionRow.of(menu))
                .queue();
    }
}
