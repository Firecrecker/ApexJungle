package com.apexjungle.listeners;

import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TicketSelectListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(TicketSelectListener.class);
    private final TicketService ticketService = new TicketService();

    @Override
    public void onStringSelectInteraction(StringSelectInteractionEvent event) {
        if (event.getComponentId().equals("ticketconfig:manage-select")) {
            handleTicketConfigManage(event);
            return;
        }
        if (event.getComponentId().startsWith("ticket:context-for-user:")) {
            handleContextForUser(event);
            return;
        }
        if (!event.getComponentId().equals("ticket:select")) return;

        if (event.getGuild() == null) {
            var guild = event.getJDA().getGuildCache().stream().findFirst().orElse(null);
            if (guild == null) {
                event.reply("❌ Nessun server disponibile per creare il ticket.")
                        .setEphemeral(true).queue();
                return;
            }
            event.deferReply(true).queue();
            net.dv8tion.jda.api.entities.Member member;
            try {
                member = guild.retrieveMemberById(event.getUser().getId()).complete();
            } catch (ErrorResponseException error) {
                log.warn("Membro {} non recuperabile nella guild {}",
                        event.getUser().getId(), guild.getId(), error);
                event.getHook().sendMessage("❌ Devi essere membro del server per aprire un ticket.")
                        .setEphemeral(true).queue();
                return;
            }
            String key = event.getValues().get(0);
            try {
                var customCategory = com.apexjungle.Bot.get().tickets()
                        .findCategory(guild.getId(), key);
                if (customCategory.isPresent()) {
                    if (!customCategory.get().active()) {
                        event.getHook().sendMessage("❌ Questa categoria ticket è stata disattivata. Scegline un'altra.")
                                .setEphemeral(true).queue();
                        return;
                    }
                    var customResult = ticketService.createCustomTicket(
                            guild, member, key, customCategory.get().label());
                    if (customResult == null) {
                        event.getHook().sendMessage(customTicketSetupError())
                                .setEphemeral(true).queue();
                    } else if (!customResult.created()) {
                        event.getHook().sendMessage("Hai già un ticket aperto: "
                                        + customResult.channel().getAsMention())
                                .setEphemeral(true).queue();
                    } else {
                        customResult.channel().sendMessage(
                                        "Ticket aperto da " + event.getUser().getAsMention())
                                .queue();
                        ticketService.sendTicketControls(customResult.channel());
                        event.getHook().sendMessage("✅ Ticket aperto in "
                                        + customResult.channel().getAsMention())
                                .setEphemeral(true).queue();
                    }
                    return;
                }
            } catch (Exception error) {
                log.error("Impossibile leggere la categoria ticket {} nella guild {}",
                        key, guild.getId(), error);
                event.getHook().sendMessage("❌ Impossibile verificare la categoria. Riprova o contatta un amministratore.")
                        .setEphemeral(true).queue();
                return;
            }
            TicketService.CategoryType type = switch (key) {
                case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
                case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
                case "altro" -> TicketService.CategoryType.OTHER;
                case "report_user" -> TicketService.CategoryType.REPORT;
                default -> null;
            };
            if (type == null) {
                event.getHook().sendMessage("❌ Categoria ticket non valida. Riapri il pannello aggiornato.")
                        .setEphemeral(true).queue();
                return;
            }
            TicketService.TicketCreationResult result =
                    ticketService.createTicket(guild, member, type);
            if (result == null) {
                event.getHook().sendMessage("❌ Non riesco a creare il ticket.")
                        .setEphemeral(true).queue();
            } else if (!result.created()) {
                event.getHook().sendMessage("Hai già un ticket aperto: "
                                + result.channel().getAsMention())
                        .setEphemeral(true).queue();
            } else {
                result.channel().sendMessage("Ticket aperto da " + event.getUser().getAsMention()).queue();
                ticketService.sendTicketControls(result.channel());
                event.getHook().sendMessage("✅ Ticket aperto in " + result.channel().getAsMention())
                        .setEphemeral(true).queue();
            }
            return;
        }

        String key = event.getValues().get(0);

        if (!key.equals("report_user")
                && !key.equals("supporto_generale")
                && !key.equals("supporto_minecraft")
                && !key.equals("altro")) {
            try {
                var customCategory = com.apexjungle.Bot.get().tickets()
                        .findCategory(event.getGuild().getId(), key);
                if (customCategory.isPresent()) {
                    if (!customCategory.get().active()) {
                        event.reply("❌ Questa categoria ticket è stata disattivata. Scegline un'altra.")
                                .setEphemeral(true).queue();
                        return;
                    }
                    TextInput topic = TextInput.create("ticket_topic",
                                    "Descrivi brevemente il tuo problema",
                                    TextInputStyle.PARAGRAPH)
                            .setRequired(true).setMinLength(10).setMaxLength(500).build();
                    java.util.List<ActionRow> rows = new java.util.ArrayList<>();
                    rows.add(ActionRow.of(topic));
                    int index = 1;
                    try {
                        String questions = com.apexjungle.Bot.get().tickets()
                                .getSetting(event.getGuild().getId(), "questions:" + key)
                                .orElse("");
                        for (String question : questions.split(";")) {
                            if (rows.size() >= 5) break;
                            String trimmed = question.trim();
                            if (trimmed.isBlank()) continue;
                            rows.add(ActionRow.of(TextInput.create("ticket_question_" + index,
                                            trimmed, TextInputStyle.PARAGRAPH)
                                    .setRequired(true).setMaxLength(500).build()));
                            index++;
                        }
                    } catch (Exception ignored) {
                    }
                    Modal modal = Modal.create("ticket:topic-modal:" + key,
                                    "🎫 " + customCategory.get().label())
                            .addComponents(rows)
                            .build();
                    event.replyModal(modal).queue();
                    return;
                }
            } catch (Exception error) {
                log.error("Impossibile leggere la categoria ticket {} nella guild {}",
                        key, event.getGuild().getId(), error);
                event.reply("❌ Impossibile verificare la categoria. Riprova o contatta un amministratore.")
                        .setEphemeral(true).queue();
                return;
            }
            event.reply("❌ Categoria ticket non valida. Riapri il pannello aggiornato.")
                    .setEphemeral(true).queue();
            return;
        }

        // ---- REPORT USER: apri modale ----
        if (key.equals("report_user")) {
            TextInput userReported = TextInput.create("user_reported", "Chi stai segnalando?",
                            TextInputStyle.SHORT)
                    .setPlaceholder("@username o nome utente")
                    .setRequired(true)
                    .setMaxLength(100)
                    .build();

            TextInput reason = TextInput.create("reason", "Per quale motivo?",
                            TextInputStyle.PARAGRAPH)
                    .setPlaceholder("Descrivi il comportamento scorretto...")
                    .setRequired(true)
                    .setMaxLength(300)
                    .build();

            TextInput proof = TextInput.create("proof", "Prove (video/foto)",
                            TextInputStyle.PARAGRAPH)
                    .setPlaceholder("Link a screenshot, video, o 'nessuna'")
                    .setRequired(false)
                    .setMaxLength(500)
                    .build();

            Modal modal = Modal.create("ticket:report-modal", "📋 Segnalazione Utente")
                    .addComponents(ActionRow.of(userReported), ActionRow.of(reason), ActionRow.of(proof))
                    .build();

            event.replyModal(modal).queue();
            return;
        }

        // ---- ALTRE CATEGORIE: apri direttamente ----
        if (!key.equals("report_user")) {
            TicketService.CategoryType type = switch (key) {
                case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
                case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
                default -> TicketService.CategoryType.OTHER;
            };
            java.util.List<net.dv8tion.jda.api.interactions.components.ActionRow> rows =
                    new java.util.ArrayList<>();
            rows.add(ActionRow.of(TextInput.create("ticket_topic",
                            "Descrivi brevemente il tuo problema",
                            TextInputStyle.PARAGRAPH)
                    .setRequired(true).setMinLength(10).setMaxLength(500).build()));
            int index = 1;
            for (String question : TicketService.getCustomQuestions(
                    event.getGuild().getId(),
                    com.apexjungle.Bot.get().config().bot(), type)) {
                if (rows.size() >= 5) break;
                rows.add(ActionRow.of(TextInput.create("ticket_question_" + index,
                                question, TextInputStyle.PARAGRAPH)
                        .setRequired(true).setMaxLength(500).build()));
                index++;
            }
            Modal modal = Modal.create("ticket:topic-modal:" + key, "🎫 Apri un ticket")
                    .addComponents(rows)
                    .build();
            event.replyModal(modal).queue();
            return;
        }

        event.deferReply(true).queue();

        TicketService.CategoryType type = switch (key) {
            case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
            case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
            case "altro" -> TicketService.CategoryType.OTHER;
            default -> null;
        };
        if (type == null || event.getMember() == null) {
            event.getHook().sendMessage("❌ Selezione ticket non valida. Riprova dal pannello.")
                    .setEphemeral(true).queue();
            return;
        }

        TicketService.TicketCreationResult result =
                ticketService.createTicket(event.getGuild(), event.getMember(), type);
        if (result == null) {
            event.getHook().sendMessage("❌ Non riesco a creare il ticket. Contatta un admin e verifica che il bot abbia il permesso **Gestisci canali**.")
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

        String staffRoleId = TicketService.getConfiguredStaffRoleId(event.getGuild().getId());

        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("🎫 Ticket Aperto")
                .setColor(new java.awt.Color(0x029602))
                .setDescription("Ciao " + event.getUser().getAsMention() + "!\n\n" +
                        "Descrivi qui il tuo problema, lo staff ti risponderà al più presto.")
                .setFooter("by ApexJungle");

        Button closeBtn = Button.danger("ticket:close-button", "🔒 Chiudi Ticket");

        if (staffRoleId != null && !staffRoleId.isBlank()) {
            channel.sendMessage("<@&" + staffRoleId + ">").queue();
        }
        channel.sendMessageEmbeds(eb.build())
                .addComponents(ActionRow.of(closeBtn))
                .queue();

        ticketService.logTicketOpen(event.getGuild(), event.getUser(), type, channel);
        event.getHook().sendMessage("✅ Ticket aperto in " + channel.getAsMention())
                .setEphemeral(true).queue();

        log.info("Ticket {} aperto da {} in {}", type.key, event.getUser().getName(), channel.getName());
    }

    private void handleTicketConfigManage(StringSelectInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null
                || !event.getMember().hasPermission(net.dv8tion.jda.api.Permission.ADMINISTRATOR)) {
            event.reply("❌ Solo gli amministratori possono gestire le categorie.")
                    .setEphemeral(true).queue();
            return;
        }
        String key = event.getValues().get(0);
        try {
            var category = com.apexjungle.Bot.get().tickets()
                    .findCategory(event.getGuild().getId(), key);
            if (category.isEmpty()) {
                event.reply("❌ Categoria non trovata.").setEphemeral(true).queue();
                return;
            }
            var current = category.get();
            String questions = com.apexjungle.Bot.get().tickets()
                    .getSetting(event.getGuild().getId(), "questions:" + key)
                    .orElse("");
            Modal modal = Modal.create("ticketconfig:edit:" + key,
                            "Modifica categoria " + current.label())
                    .addComponents(
                            optionalInput("label", "Nome categoria", current.label(), true, 100),
                            optionalInput("emoji", "Emoji", current.emoji(), true, 40),
                            optionalInput("category_id", "ID categoria Discord",
                                    current.discordCategoryId(), true, 20),
                            optionalInput("transcript_channel_id", "ID canale transcript",
                                    current.transcriptChannelId(), true, 20),
                            optionalInput("active", "Attiva (true/false)", "true", true, 5))
                    .build();
            event.replyModal(modal).queue();
        } catch (Exception error) {
            event.reply("❌ Impossibile aprire la configurazione categoria.")
                    .setEphemeral(true).queue();
        }
    }

    private static ActionRow optionalInput(String id, String label, String value,
                                           boolean required, int maxLength) {
        TextInput.Builder builder = TextInput.create(id, label, TextInputStyle.SHORT)
                .setRequired(required).setMaxLength(maxLength);
        if (value != null && !value.isBlank()) builder.setValue(value);
        return ActionRow.of(builder.build());
    }

    private void handleContextForUser(StringSelectInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) return;
        // Il menu è visibile a tutti nel canale: il permesso va verificato anche alla selezione.
        if (!TicketService.isStaff(event.getMember())) {
            event.reply("❌ Solo lo staff può usare questo menu.")
                    .setEphemeral(true).queue();
            return;
        }
        String targetId = event.getComponentId().substring("ticket:context-for-user:".length());
        event.deferReply(true).queue();
        net.dv8tion.jda.api.entities.Member target;
        try {
            target = event.getGuild().retrieveMemberById(targetId).complete();
        } catch (ErrorResponseException error) {
            log.warn("Membro {} non recuperabile nella guild {}",
                    targetId, event.getGuild().getId(), error);
            event.getHook().sendMessage("❌ Utente non trovato nel server.").setEphemeral(true).queue();
            return;
        }
        String key = event.getValues().get(0);
        try {
            var custom = com.apexjungle.Bot.get().tickets()
                    .findCategory(event.getGuild().getId(), key);
            if (custom.isPresent()) {
                if (!custom.get().active()) {
                    event.getHook().sendMessage("❌ Questa categoria ticket è stata disattivata.")
                            .setEphemeral(true).queue();
                    return;
                }
                var customResult = ticketService.createCustomTicket(
                        event.getGuild(), target, key, custom.get().label());
                if (customResult == null) {
                    event.getHook().sendMessage(customTicketSetupError())
                            .setEphemeral(true).queue();
                } else if (!customResult.created()) {
                    event.getHook().sendMessage("L'utente ha già un ticket aperto in questa categoria: "
                                    + customResult.channel().getAsMention())
                            .setEphemeral(true).queue();
                } else {
                    customResult.channel().sendMessage(
                                    "Ticket aperto per " + target.getAsMention())
                            .queue();
                    ticketService.sendTicketControls(customResult.channel());
                    event.getHook().sendMessage("✅ Ticket creato in " + customResult.channel().getAsMention())
                            .setEphemeral(true).queue();
                }
                return;
            }
        } catch (Exception error) {
            log.error("Impossibile leggere la categoria ticket {} nella guild {}",
                    key, event.getGuild().getId(), error);
            event.getHook().sendMessage("❌ Impossibile verificare la categoria. Riprova o contatta un amministratore.")
                    .setEphemeral(true).queue();
            return;
        }
        TicketService.CategoryType type = switch (key) {
            case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
            case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
            case "altro" -> TicketService.CategoryType.OTHER;
            case "report_user" -> TicketService.CategoryType.REPORT;
            default -> null;
        };
        if (type == null) {
            event.getHook().sendMessage("❌ Categoria ticket non valida.")
                    .setEphemeral(true).queue();
            return;
        }
        var result = ticketService.createTicket(event.getGuild(), target, type);
        if (result == null) {
            event.getHook().sendMessage("❌ Non riesco a creare il ticket.")
                    .setEphemeral(true).queue();
        } else if (!result.created()) {
            event.getHook().sendMessage("L'utente ha già un ticket aperto in questa categoria: "
                            + result.channel().getAsMention())
                    .setEphemeral(true).queue();
        } else {
            result.channel().sendMessage("Ticket aperto per " + target.getAsMention()).queue();
            ticketService.sendTicketControls(result.channel());
            event.getHook().sendMessage("✅ Ticket creato in " + result.channel().getAsMention())
                    .setEphemeral(true).queue();
        }
    }

    private static String customTicketSetupError() {
        return "❌ Non riesco a creare il ticket. Un amministratore controlli in "
                + "**/ticket-config → Generale** il ruolo staff e, nella categoria, "
                + "la categoria Discord e il canale transcript. Verificare anche che il bot "
                + "abbia il permesso **Gestisci canali**.";
    }
}