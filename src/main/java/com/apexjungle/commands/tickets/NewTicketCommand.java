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
        StringSelectMenu menu = StringSelectMenu.create("ticket:select")
                .setPlaceholder("Scegli la categoria...")
                .addOption("Supporto Generale", "supporto_generale")
                .addOption("Report User", "report_user")
                .addOption("Supporto Minecraft", "supporto_minecraft")
                .addOption("Altro", "altro")
                .setMinValues(1).setMaxValues(1).build();
        event.reply("🎫 Seleziona la categoria del tuo ticket:")
                .setEphemeral(true)
                .addComponents(ActionRow.of(menu))
                .queue();
    }
}
