package com.apexjungle.listeners;

import com.apexjungle.services.TicketService;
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
        if (event.getModalId().equals("ticket:topic-change-modal")) {
            handleTopicChange(event);
            return;
        }
        if (event.getModalId().startsWith("ticket:topic-modal:")) {
            handleTopicModal(event);
            return;
        }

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

        String staffRoleId = com.apexjungle.Bot.get().config().bot().staffRoleId();

        // Embed con i dettagli della segnalazione
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("⚠️ Segnalazione Utente")
                .setColor(new Color(0xFEE75C))
                .setDescription("Segnalazione inviata da " + event.getUser().getAsMention())
                .addField("👤 Utente segnalato", userReported, false)
                .addField("📄 Motivo", reason, false)
                .addField("📎 Prove", proof, false)
                .setFooter("by ApexJungle")
                .setTimestamp(java.time.Instant.now());

        if (staffRoleId != null && !staffRoleId.isBlank()) {
            channel.sendMessage("<@&" + staffRoleId + ">").queue();
        }
        channel.sendMessageEmbeds(eb.build()).queue();
        ticketService.sendTicketControls(channel);

        ticketService.logTicketOpen(event.getGuild(), event.getUser(),
                TicketService.CategoryType.REPORT, channel);

        event.getHook().sendMessage("✅ Ticket aperto in " + channel.getAsMention())
                .setEphemeral(true).queue();

        log.info("Ticket report aperto da {} in {}", event.getUser().getName(), channel.getName());
    }

    private void handleTopicChange(ModalInteractionEvent event) {
        if (!(event.getChannel() instanceof TextChannel channel)
                || !ticketService.isOpenTicketChannel(channel)) {
            event.reply("❌ Usa questo comando dentro un ticket aperto.")
                    .setEphemeral(true).queue();
            return;
        }
        String topic = event.getValue("ticket_topic").getAsString();
        if (!ticketService.setTicketTopic(channel, TicketService.escapeReportMentions(topic))) {
            event.reply("❌ Impossibile cambiare l'argomento.")
                    .setEphemeral(true).queue();
            return;
        }
        event.reply("✅ Argomento aggiornato.").setEphemeral(true).queue();
    }

    private void handleTopicModal(ModalInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            event.reply("❌ I ticket possono essere aperti solo da un server.")
                    .setEphemeral(true).queue();
            return;
        }

        String key = event.getModalId().substring("ticket:topic-modal:".length());
        TicketService.CategoryType type = switch (key) {
            case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
            case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
            case "altro" -> TicketService.CategoryType.OTHER;
            default -> null;
        };
        if (type == null) {
            event.reply("❌ Categoria ticket non valida.").setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        String topic = TicketService.escapeReportMentions(
                event.getValue("ticket_topic").getAsString());

        TicketService.TicketCreationResult result =
                ticketService.createTicket(event.getGuild(), event.getMember(), type);
        if (result == null) {
            event.getHook().sendMessage("❌ Non riesco a creare il ticket.")
                    .setEphemeral(true).queue();
            return;
        }
        if (!result.created()) {
            event.getHook().sendMessage("Hai già un ticket aperto per questa categoria: "
                            + result.channel().getAsMention())
                    .setEphemeral(true).queue();
            return;
        }

        TextChannel channel = result.channel();
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("🎫 " + type.label)
                .setDescription("Ticket aperto da " + event.getUser().getAsMention())
                .addField("Argomento", topic, false)
                .setColor(new Color(0x5865F2))
                .setFooter("by ApexJungle")
                .setTimestamp(java.time.Instant.now());
        int index = 1;
        for (String question : TicketService.getCustomQuestions(
                com.apexjungle.Bot.get().config().bot(), type)) {
            String answer = event.getValue("ticket_question_" + index) != null
                    ? event.getValue("ticket_question_" + index).getAsString()
                    : "Nessuna risposta";
            eb.addField(question, TicketService.escapeReportMentions(answer), false);
            index++;
        }
        channel.sendMessageEmbeds(eb.build()).queue();
        ticketService.sendTicketControls(channel);
        ticketService.logTicketOpen(event.getGuild(), event.getUser(), type, channel);
        event.getHook().sendMessage("✅ Ticket aperto in " + channel.getAsMention())
                .setEphemeral(true).queue();
        log.info("Ticket {} aperto da {} in {}", type.key, event.getUser().getName(), channel.getName());
    }
}