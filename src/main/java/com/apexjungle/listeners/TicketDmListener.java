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

        StringSelectMenu.Builder menu = StringSelectMenu.create("ticket:select")
                .setPlaceholder("Scegli il tipo di ticket...")
                .setMinValues(1)
                .setMaxValues(1);
        try {
            var categories = Bot.get().tickets().listCategories(guild.getId());
            if (categories.isEmpty()) {
                menu.addOption("Supporto Generale", "supporto_generale")
                        .addOption("Report User", "report_user")
                        .addOption("Supporto Minecraft", "supporto_minecraft")
                        .addOption("Altro", "altro");
            } else {
                for (var category : categories) {
                    menu.addOption(category.label(), category.key(), null,
                            net.dv8tion.jda.api.entities.emoji.Emoji.fromFormatted(category.emoji()));
                }
            }
        } catch (Exception ignored) {
        }

        event.getChannel().sendMessage(
                        "👋 Hai scelto ApexJungle per aprire un ticket.\nSeleziona una categoria:")
                .setComponents(ActionRow.of(menu.build()))
                .queue();
    }
}
