package com.apexjungle.listeners;

import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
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
            var member = guild.retrieveMemberById(event.getUser().getId()).complete();
            if (member == null) {
                event.reply("❌ Devi essere membro del server per aprire un ticket.")
                        .setEphemeral(true).queue();
                return;
            }
            String key = event.getValues().get(0);
            TicketService.CategoryType type = switch (key) {
                case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
                case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
                case "altro" -> TicketService.CategoryType.OTHER;
                default -> TicketService.CategoryType.REPORT;
            };
            event.deferReply(true).queue();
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

    private void handleContextForUser(StringSelectInteractionEvent event) {
        if (event.getGuild() == null) return;
        String targetId = event.getComponentId().substring("ticket:context-for-user:".length());
        var target = event.getGuild().retrieveMemberById(targetId).complete();
        if (target == null) {
            event.reply("❌ Utente non trovato nel server.").setEphemeral(true).queue();
            return;
        }
        String key = event.getValues().get(0);
        TicketService.CategoryType type = switch (key) {
            case "supporto_generale" -> TicketService.CategoryType.SUPPORT;
            case "supporto_minecraft" -> TicketService.CategoryType.MINECRAFT;
            case "altro" -> TicketService.CategoryType.OTHER;
            default -> TicketService.CategoryType.REPORT;
        };
        var result = ticketService.createTicket(event.getGuild(), target, type);
        if (result == null) {
            event.reply("❌ Non riesco a creare il ticket.")
                    .setEphemeral(true).queue();
        } else if (!result.created()) {
            event.reply("L'utente ha già un ticket aperto in questa categoria: "
                            + result.channel().getAsMention())
                    .setEphemeral(true).queue();
        } else {
            result.channel().sendMessage("Ticket aperto per " + target.getAsMention()).queue();
            ticketService.sendTicketControls(result.channel());
            event.reply("✅ Ticket creato in " + result.channel().getAsMention())
                    .setEphemeral(false).queue();
        }
    }
}