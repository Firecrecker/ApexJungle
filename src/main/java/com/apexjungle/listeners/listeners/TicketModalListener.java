package com.apexjungle.listeners;

import com.apexjungle.Bot;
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
        if (event.getModalId().equals("ticketconfig:add-category")) {
            handleAddCustomCategory(event);
            return;
        }
        if (event.getModalId().startsWith("ticketconfig:edit:")) {
            handleEditCustomCategory(event);
            return;
        }
        if (event.getModalId().startsWith("ticketconfig:save:")) {
            handleTicketConfigSave(event);
            return;
        }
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

        String staffRoleId = TicketService.getConfiguredStaffRoleId(event.getGuild().getId());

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

    private void handleTicketConfigSave(ModalInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null
                || !event.getMember().hasPermission(net.dv8tion.jda.api.Permission.ADMINISTRATOR)) {
            event.reply("❌ Solo gli amministratori possono configurare i ticket.")
                    .setEphemeral(true).queue();
            return;
        }
        String section = event.getModalId().substring("ticketconfig:save:".length());
        try {
            if (section.equals("general")) {
                String staffRoleId = event.getValue("staff_role_id") != null
                        ? event.getValue("staff_role_id").getAsString().trim()
                        : "";
                String logChannelId = event.getValue("log_channel_id") != null
                        ? event.getValue("log_channel_id").getAsString().trim()
                        : "";
                if (!staffRoleId.isBlank() && event.getGuild().getRoleById(staffRoleId) == null) {
                    event.reply("❌ Ruolo staff non trovato nel server.")
                            .setEphemeral(true).queue();
                    return;
                }
                if (!logChannelId.isBlank()
                        && event.getGuild().getTextChannelById(logChannelId) == null) {
                    event.reply("❌ Canale log non trovato nel server.")
                            .setEphemeral(true).queue();
                    return;
                }
                Bot.get().tickets().saveSetting(event.getGuild().getId(), "staff_role_id", staffRoleId);
                Bot.get().tickets().saveSetting(event.getGuild().getId(), "log_channel_id", logChannelId);
                Bot.get().tickets().saveSetting(event.getGuild().getId(), "archive_enabled",
                        event.getValue("archive_enabled").getAsString().trim());
                Bot.get().tickets().saveSetting(event.getGuild().getId(), "dm_enabled",
                        event.getValue("dm_enabled").getAsString().trim());
                String inactive = event.getValue("inactive_hours").getAsString().trim();
                int hours;
                try {
                    hours = Integer.parseInt(inactive);
                    if (hours <= 0) throw new NumberFormatException();
                } catch (NumberFormatException error) {
                    event.reply("❌ Ore inattività non valide.")
                            .setEphemeral(true).queue();
                    return;
                }
                Bot.get().tickets().saveSetting(event.getGuild().getId(), "inactive_hours",
                        String.valueOf(hours));
                event.reply("✅ Impostazioni generali ticket salvate.")
                        .setEphemeral(true).queue();
                return;
            }

            String key = switch (section) {
                case "support" -> "supporto_generale";
                case "report" -> "report_user";
                case "minecraft" -> "supporto_minecraft";
                default -> "altro";
            };
            String label = event.getValue("label").getAsString().trim();
            String emoji = event.getValue("emoji").getAsString().trim();
            String categoryId = event.getValue("category_id").getAsString().trim();
            String transcriptId = event.getValue("transcript_channel_id").getAsString().trim();
            if (event.getGuild().getCategoryById(categoryId) == null) {
                event.reply("❌ Categoria Discord non trovata.")
                        .setEphemeral(true).queue();
                return;
            }
            if (event.getGuild().getTextChannelById(transcriptId) == null) {
                event.reply("❌ Canale transcript non trovato.")
                        .setEphemeral(true).queue();
                return;
            }
            int order = switch (section) {
                case "support" -> 1;
                case "report" -> 2;
                case "minecraft" -> 3;
                default -> 4;
            };
            Bot.get().tickets().saveCategory(new com.apexjungle.database.model.TicketCategory(
                    event.getGuild().getId(), key, label, emoji, categoryId, transcriptId, true, order));
            String questions = event.getValue("questions") != null
                    ? event.getValue("questions").getAsString().trim()
                    : "";
            Bot.get().tickets().saveSetting(event.getGuild().getId(),
                    "questions:" + key, questions);
            event.reply("✅ Categoria ticket `" + label + "` salvata.")
                    .setEphemeral(true).queue();
        } catch (Exception error) {
            event.reply("❌ Errore salvando la configurazione ticket.")
                    .setEphemeral(true).queue();
        }
    }

    private void handleAddCustomCategory(ModalInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null
                || !event.getMember().hasPermission(net.dv8tion.jda.api.Permission.ADMINISTRATOR)) {
            event.reply("❌ Solo gli amministratori possono aggiungere categorie.")
                    .setEphemeral(true).queue();
            return;
        }
        try {
            String label = event.getValue("label").getAsString().trim();
            String key = label.toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", "-")
                    .replaceAll("^-|-$", "");
            String emoji = event.getValue("emoji").getAsString().trim();
            String categoryId = event.getValue("category_id").getAsString().trim();
            String transcriptId = event.getValue("transcript_channel_id").getAsString().trim();
            if (key.length() < 2) {
                event.reply("❌ La chiave deve contenere almeno 2 caratteri.")
                        .setEphemeral(true).queue();
                return;
            }
            if (event.getGuild().getCategoryById(categoryId) == null) {
                event.reply("❌ Categoria Discord non trovata.")
                        .setEphemeral(true).queue();
                return;
            }
            if (event.getGuild().getTextChannelById(transcriptId) == null) {
                event.reply("❌ Canale transcript non trovato.")
                        .setEphemeral(true).queue();
                return;
            }
            var categories = Bot.get().tickets().listCategories(event.getGuild().getId());
            Bot.get().tickets().saveCategory(new com.apexjungle.database.model.TicketCategory(
                    event.getGuild().getId(), key, label, emoji, categoryId,
                    transcriptId, true, categories.size() + 1));
            String questions = event.getValue("questions") != null
                    ? event.getValue("questions").getAsString().trim()
                    : "";
            Bot.get().tickets().saveSetting(event.getGuild().getId(),
                    "questions:" + key, questions);
            event.reply("✅ Categoria personalizzata `" + label + "` aggiunta.")
                    .setEphemeral(true).queue();
        } catch (Exception error) {
            event.reply("❌ Impossibile aggiungere la categoria.")
                    .setEphemeral(true).queue();
        }
    }

    private void handleEditCustomCategory(ModalInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null
                || !event.getMember().hasPermission(net.dv8tion.jda.api.Permission.ADMINISTRATOR)) {
            event.reply("❌ Solo gli amministratori possono modificare categorie.")
                    .setEphemeral(true).queue();
            return;
        }
        String key = event.getModalId().substring("ticketconfig:edit:".length());
        try {
            var existing = Bot.get().tickets().findCategory(event.getGuild().getId(), key);
            if (existing.isEmpty()) {
                event.reply("❌ Categoria non trovata.")
                        .setEphemeral(true).queue();
                return;
            }
            String label = event.getValue("label").getAsString().trim();
            String emoji = event.getValue("emoji").getAsString().trim();
            String categoryId = event.getValue("category_id").getAsString().trim();
            String transcriptId = event.getValue("transcript_channel_id").getAsString().trim();
            String activeValue = event.getValue("active") != null
                    ? event.getValue("active").getAsString().trim()
                    : "true";
            boolean active = activeValue.equalsIgnoreCase("true");
            if (event.getGuild().getCategoryById(categoryId) == null
                    || event.getGuild().getTextChannelById(transcriptId) == null) {
                event.reply("❌ Categoria o transcript Discord non trovato.")
                        .setEphemeral(true).queue();
                return;
            }
            Bot.get().tickets().saveCategory(new com.apexjungle.database.model.TicketCategory(
                    event.getGuild().getId(), key, label, emoji, categoryId,
                    transcriptId, active, existing.get().displayOrder()));
            event.reply(active
                            ? "✅ Categoria `" + label + "` aggiornata."
                            : "✅ Categoria `" + label + "` disattivata.")
                    .setEphemeral(true).queue();
        } catch (Exception error) {
            event.reply("❌ Impossibile modificare la categoria.")
                    .setEphemeral(true).queue();
        }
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
        java.util.Optional<com.apexjungle.database.model.TicketCategory> customCategory;
        try {
            customCategory = Bot.get().tickets()
                    .findCategory(event.getGuild().getId(), key);
        } catch (Exception error) {
            log.error("Impossibile leggere la categoria ticket {} nella guild {}",
                    key, event.getGuild().getId(), error);
            event.reply("❌ Impossibile verificare la categoria. Riprova o contatta un amministratore.")
                    .setEphemeral(true).queue();
            return;
        }

        if (customCategory.isPresent()) {
            var category = customCategory.get();
            if (!category.active()) {
                event.reply("❌ Questa categoria ticket è stata disattivata. Riapri il pannello aggiornato.")
                        .setEphemeral(true).queue();
                return;
            }
            event.deferReply(true).queue();
            String topic = TicketService.escapeReportMentions(
                    event.getValue("ticket_topic").getAsString());
            var result = ticketService.createCustomTicket(
                    event.getGuild(), event.getMember(), key, category.label());
            if (result == null) {
                event.getHook().sendMessage(customTicketSetupError())
                        .setEphemeral(true).queue();
                return;
            }
            if (!result.created()) {
                event.getHook().sendMessage("Hai già un ticket aperto per questa categoria: "
                                + result.channel().getAsMention())
                        .setEphemeral(true).queue();
                return;
            }
            try {
                EmbedBuilder eb = new EmbedBuilder()
                        .setTitle("🎫 " + category.label())
                        .setDescription("Ticket aperto da " + event.getUser().getAsMention())
                        .addField("Argomento", topic, false)
                        .setColor(new Color(0x5865F2))
                        .setFooter("by ApexJungle")
                        .setTimestamp(java.time.Instant.now());
                String questions = Bot.get().tickets()
                        .getSetting(event.getGuild().getId(), "questions:" + key)
                        .orElse("");
                int index = 1;
                for (String question : questions.split(";")) {
                    String trimmed = question.trim();
                    if (trimmed.isBlank()) continue;
                    var answer = event.getValue("ticket_question_" + index);
                    eb.addField(trimmed,
                            answer != null ? TicketService.escapeReportMentions(answer.getAsString())
                                    : "Nessuna risposta",
                            false);
                    index++;
                }
                result.channel().sendMessageEmbeds(eb.build()).queue();
                ticketService.sendTicketControls(result.channel());
                event.getHook().sendMessage("✅ Ticket aperto in "
                                + result.channel().getAsMention())
                        .setEphemeral(true).queue();
            } catch (Exception error) {
                log.error("Ticket {} creato ma impossibile inviare il messaggio iniziale",
                        result.channel().getId(), error);
                event.getHook().sendMessage("⚠️ Il ticket è stato creato in "
                                + result.channel().getAsMention()
                                + ", ma non sono riuscito a inviare il messaggio iniziale. Avvisa lo staff.")
                        .setEphemeral(true).queue();
            }
            return;
        }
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
                event.getGuild().getId(),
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

    private static String customTicketSetupError() {
        return "❌ Non riesco a creare il ticket. Un amministratore controlli in "
                + "**/ticket-config → Generale** il ruolo staff e, nella categoria, "
                + "la categoria Discord e il canale transcript. Verificare anche che il bot "
                + "abbia il permesso **Gestisci canali**.";
    }
}