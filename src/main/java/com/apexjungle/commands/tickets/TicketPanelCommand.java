package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;
import java.util.ArrayList;
import java.util.List;

public class TicketPanelCommand extends AbstractCommand {

    @Override public String name() { return "ticket"; }
    @Override public String description() { return "Invia il pannello di apertura ticket (solo staff)"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("🎟️ Supporto Ticket")
                .setColor(BOT_COLOR)
                .setDescription(
                        "**Assistenza**\n" +
                        "Seleziona il topic che più si addice alle tue esigenze, lo staff ti risponderà al più presto!\n\n" +
                        "Ricordiamo che questa categoria è utilizzabile solo per questioni inerenti a questo server. " +
                        "L'abuso sarà sanzionato."
                )
                .setFooter("by ApexJungle");

        StringSelectMenu.Builder menuBuilder = StringSelectMenu.create("ticket:select")
                .setPlaceholder("Scegli il tipo di supporto...");
        try {
            var categories = com.apexjungle.Bot.get().tickets()
                    .listCategories(event.getGuild().getId());
            if (categories.isEmpty()) {
                menuBuilder
                        .addOption("Supporto Generale", "supporto_generale",
                                "Per domande o problemi generici", Emoji.fromUnicode("📩"))
                        .addOption("Report User", "report_user",
                                "Segnala un utente per comportamenti scorretti", Emoji.fromUnicode("⚠️"))
                        .addOption("Supporto Minecraft", "supporto_minecraft",
                                "Aiuto tecnico o problemi col server", Emoji.fromUnicode("⛏️"))
                        .addOption("Altro", "altro",
                                "Richieste che non rientrano nelle categorie sopra", Emoji.fromUnicode("❓"));
            } else {
                for (var category : categories) {
                    menuBuilder.addOption(category.label(), category.key(),
                            null, Emoji.fromFormatted(category.emoji()));
                }
            }
        } catch (Exception error) {
            error(event, "Impossibile leggere le categorie ticket."); return;
        }
        StringSelectMenu menu = menuBuilder.build();

        event.getChannel().sendMessageEmbeds(eb.build())
                .addActionRow(menu)
                .queue();

        success(event, "Pannello ticket inviato.");
    }
}