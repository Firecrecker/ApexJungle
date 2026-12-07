package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.EnumSet;

public class TicketAddCommand extends AbstractCommand {
    @Override public String name() { return "add"; }
    @Override public String description() { return "Aggiunge un membro al ticket"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.USER, "member", "Membro da aggiungere", true);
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
        channel.getManager().putPermissionOverride(member,
                        EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                Permission.MESSAGE_HISTORY),
                        null)
                .queue(ok -> success(event, "Aggiunto " + member.getAsMention() + " al ticket."),
                        error -> error(event, "Impossibile aggiungere il membro."));
    }
}
