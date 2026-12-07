package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;

public class NewTicketCommand extends AbstractCommand {
    @Override public String name() { return "new"; }
    @Override public String description() { return "Apre un nuovo ticket"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            error(event, "Questo comando può essere usato solo nei server."); return;
        }
        StringSelectMenu.Builder menu = StringSelectMenu.create("ticket:select")
                .setPlaceholder("Scegli la categoria...")
                .setMinValues(1).setMaxValues(1);
        try {
            var categories = com.apexjungle.Bot.get().tickets()
                    .listCategories(event.getGuild().getId());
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
        event.reply("🎫 Seleziona la categoria del tuo ticket:")
                .setEphemeral(true)
                .addComponents(ActionRow.of(menu.build()))
                .queue();
    }
}
