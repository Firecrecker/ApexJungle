package com.apexjungle.commands.tickets;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class TicketTransferCommand extends AbstractCommand {
    @Override public String name() { return "transfer"; }
    @Override public String description() { return "Trasferisce il claim del ticket a un membro dello staff"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.USER, "membro", "Membro dello staff a cui trasferire il ticket", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        if (!TicketService.isStaff(event.getMember())) {
            error(event, "Solo lo staff può usare questo comando."); return;
        }
        if (!(event.getChannel() instanceof TextChannel channel)
                || !new TicketService().isOpenTicketChannel(channel)) {
            error(event, "Usa questo comando dentro un ticket aperto."); return;
        }
        Member target = event.getOption("membro").getAsMember();
        if (target == null || !TicketService.isStaff(target)) {
            error(event, "Il membro selezionato non è dello staff."); return;
        }
        try {
            Bot.get().tickets().claim(channel.getId(), target.getId());
            success(event, "Ticket trasferito a " + target.getAsMention() + ".");
        } catch (Exception error) {
            error(event, "Impossibile trasferire il ticket.");
        }
    }
}
