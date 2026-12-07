package com.discordbotv2.listeners;

import com.discordbotv2.services.TicketService;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;

public class TicketModalListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(TicketModalListener.class);
    private final TicketService ticketService = new TicketService();

    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        if (!event.getModalId().equals("ticket:report-modal")) return;

        event.deferReply(true).queue();

        if (event.getGuild() == null || event.getMember() == null) {
            event.getHook().sendMessage("❌ I report possono essere aperti solo da un server.")
                    .setEphemeral(true).queue();
            return;
        }

        String userReported = TicketService.escapeReportMentions(
                event.getValue("user_reported").getAsString());
        String reason = TicketService.escapeReportMentions(
                event.getValue("reason").getAsString());
        String proof = event.getValue("proof") != null && !event.getValue("proof").getAsString().isBlank()
                ? TicketService.escapeReportMentions(event.getValue("proof").getAsString())
                : "Nessuna specificata";

        TicketService.TicketCreationResult result = ticketService.createTicket(
                event.getGuild(),
                event.getMember(),
                TicketService.CategoryType.REPORT
        );

        if (result == null) {
            event.getHook().sendMessage("❌ Non riesco a creare il ticket. Contatta un admin e verifica che il bot abbia il permesso **Gestisci canali**.")
                    .setEphemeral(true).queue();
            return;
        }
        if (!result.created()) {
            event.getHook().sendMessage("Hai già un report aperto: "
                            + result.channel().getAsMention())
                    .setEphemeral(true).queue();
            return;
        }
        TextChannel channel = result.channel();

        String staffRoleId = com.discordbotv2.Bot.get().config().bot().staffRoleId();

        // Embed con i dettagli della segnalazione
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("⚠️ Segnalazione Utente")
                .setColor(new Color(0xFEE75C))
                .setDescription("Segnalazione inviata da " + event.getUser().getAsMention())
                .addField("👤 Utente segnalato", userReported, false)
                .addField("📄 Motivo", reason, false)
                .addField("📎 Prove", proof, false)
                .setFooter("by La Giungla")
                .setTimestamp(java.time.Instant.now());

        Button closeBtn = Button.danger("ticket:close-button", "🔒 Chiudi Ticket");

        if (staffRoleId != null && !staffRoleId.isBlank()) {
            channel.sendMessage("<@&" + staffRoleId + ">").queue();
        }
        channel.sendMessageEmbeds(eb.build())
                .addComponents(ActionRow.of(closeBtn))
                .queue();

        ticketService.logTicketOpen(event.getGuild(), event.getUser(),
                TicketService.CategoryType.REPORT, channel);

        event.getHook().sendMessage("✅ Ticket aperto in " + channel.getAsMention())
                .setEphemeral(true).queue();

        log.info("Ticket report aperto da {} in {}", event.getUser().getName(), channel.getName());
    }
}