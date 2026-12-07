package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

import java.awt.Color;

public class TicketConfigCommand extends AbstractCommand {
    @Override public String name() { return "ticket-config"; }
    @Override public String description() { return "Configura ticket, categorie e transcript da Discord"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            error(event, "Solo nei server."); return;
        }
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("⚙️ Configurazione Ticket")
                .setDescription("Scegli cosa configurare. Le impostazioni vengono salvate nel database.")
                .setColor(new Color(0x5865F2))
                .setFooter("by ApexJungle");
        event.getChannel().sendMessageEmbeds(embed.build())
                .setComponents(
                        ActionRow.of(
                                Button.primary("ticketconfig:general", "Generali"),
                                Button.secondary("ticketconfig:support", "Supporto"),
                                Button.secondary("ticketconfig:report", "Report")),
                        ActionRow.of(
                                Button.secondary("ticketconfig:minecraft", "Minecraft"),
                                Button.secondary("ticketconfig:other", "Altro"),
                                Button.success("ticketconfig:add", "Aggiungi categoria")),
                        ActionRow.of(
                                Button.primary("ticketconfig:manage", "Gestisci categorie")))
                .queue();
        success(event, "Pannello configurazione ticket inviato.");
    }
}
