package com.apexjungle.listeners;

import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.events.interaction.command.MessageContextInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.UserContextInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;

public class TicketContextListener extends ListenerAdapter {
    @Override
    public void onMessageContextInteraction(MessageContextInteractionEvent event) {
        if (event.getName().equals("Pin message")) {
            if (event.getGuild() == null || event.getMember() == null) return;
            if (!(event.getChannel() instanceof net.dv8tion.jda.api.entities.channel.concrete.TextChannel channel)
                    || !new TicketService().isOpenTicketChannel(channel)) {
                event.reply("❌ Usa questo comando dentro un ticket.").setEphemeral(true).queue();
                return;
            }
            event.getTarget().pin().queue(
                    ok -> event.reply("📌 Messaggio fissato nel ticket.")
                            .setEphemeral(true).queue(),
                    error -> event.reply("❌ Impossibile fissare il messaggio.")
                            .setEphemeral(true).queue());
            return;
        }
        if (!event.getName().equals("Create a ticket from message")) return;
        if (event.getGuild() == null || event.getMember() == null) return;
        if (!TicketService.isStaff(event.getMember())) {
            event.reply("❌ Solo lo staff può usare questo comando.")
                    .setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        net.dv8tion.jda.api.entities.Member member;
        try {
            member = event.getGuild().retrieveMemberById(
                    event.getTarget().getAuthor().getId()).complete();
        } catch (ErrorResponseException error) {
            event.getHook().sendMessage("❌ Mittente del messaggio non trovato nel server.")
                    .setEphemeral(true).queue();
            return;
        }
        var result = new TicketService().createTicket(
                event.getGuild(), member, TicketService.CategoryType.REPORT);
        if (result == null) {
            event.getHook().sendMessage("❌ Non riesco a creare il ticket report.")
                    .setEphemeral(true).queue();
            return;
        }
        result.channel().sendMessage(
                        "⚠️ Ticket creato dal messaggio di " + member.getAsMention()
                                + "\nRiferimento: " + event.getTarget().getJumpUrl())
                .queue();
        new TicketService().sendTicketControls(result.channel());
        event.getHook().sendMessage("✅ Ticket creato in " + result.channel().getAsMention())
                .setEphemeral(true).queue();
    }

    @Override
    public void onUserContextInteraction(UserContextInteractionEvent event) {
        if (!event.getName().equals("Create a ticket for user")) return;
        if (event.getGuild() == null || event.getMember() == null) return;
        if (!TicketService.isStaff(event.getMember())) {
            event.reply("❌ Solo lo staff può usare questo comando.")
                    .setEphemeral(true).queue();
            return;
        }

        StringSelectMenu.Builder menu = StringSelectMenu.create("ticket:context-for-user:" + event.getTarget().getId())
                .setPlaceholder("Categoria per il ticket...")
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
        event.reply("🎫 " + event.getMember().getAsMention()
                        + " vuole aprire un ticket per " + event.getTarget().getAsMention()
                        + ". Seleziona la categoria:")
                .addComponents(ActionRow.of(menu.build()))
                .setEphemeral(false)
                .queue();
    }
}
