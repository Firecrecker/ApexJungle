package com.apexjungle.commands.tickets;

import com.apexjungle.commands.AbstractCommand;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;

public class TicketTopicCommand extends AbstractCommand {
    @Override public String name() { return "topic"; }
    @Override public String description() { return "Cambia l'argomento del ticket"; }
    @Override public String category() { return "Ticket"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        TextInput topic = TextInput.create("ticket_topic", "Argomento",
                        TextInputStyle.PARAGRAPH)
                .setRequired(true).setMaxLength(500).build();
        Modal modal = Modal.create("ticket:topic-change-modal", "Cambia argomento")
                .addComponents(ActionRow.of(topic)).build();
        event.replyModal(modal).queue();
    }
}
