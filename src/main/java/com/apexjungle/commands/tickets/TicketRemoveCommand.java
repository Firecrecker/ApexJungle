package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketRemoveCommand extends AbstractCommand {
    @Override public String name() { return "remove"; }
    @Override public String description() { return "Rimuove un membro dal ticket"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.USER, "member", "Membro da rimuovere", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!(event.getChannel() instanceof TextChannel channel)
                || !new TicketService().isOpenTicketChannel(channel)) {
            error(event, "Usa questo comando dentro un ticket."); return;
        }
        Member member = event.getOption("member").getAsMember();
        if (member == null) {
            error(event, "Membro non trovato."); return;
        }
        channel.getManager().removePermissionOverride(member)
                .queue(ok -> success(event, "Rimosso " + member.getAsMention() + " dal ticket."),
                        error -> error(event, "Impossibile rimuovere il membro."));
    }
}
