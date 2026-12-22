package com.apexjungle.listeners;

import com.apexjungle.Bot;
import com.apexjungle.services.TicketService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;

public class TicketButtonListener extends ListenerAdapter {

    private final TicketService ticketService = new TicketService();

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) return;
        if (event.getComponentId().startsWith("ticketconfig:")) {
            handleTicketConfig(event);
            return;
        }
        if (event.getComponentId().equals("ticket:claim-button")
                || event.getComponentId().equals("ticket:release-button")
                || event.getComponentId().equals("ticket:transcript-button")) {
            handleTicketControl(event);
            return;
        }
        if (!event.getComponentId().equals("ticket:close-button")) return;

        if (event.getGuild() == null) return;

        Member member = event.getMember();
        if (member == null) return;

        // Verifica ruolo staff o admin
        String staffRoleId = TicketService.getConfiguredStaffRoleId(event.getGuild().getId());
        boolean isStaff = (staffRoleId != null && !staffRoleId.isBlank() &&
                member.getRoles().stream().anyMatch(r -> r.getId().equals(staffRoleId)));
        boolean isAdmin = member.hasPermission(Permission.ADMINISTRATOR);

        boolean isCreator = false;
        if (event.getChannel() instanceof TextChannel channel) {
            try {
                var ticket = Bot.get().tickets().findByChannel(channel.getId());
                isCreator = ticket.isPresent()
                        && ticket.get().userId().equals(event.getUser().getId());
            } catch (Exception ignored) {
            }
        }

        if (!isStaff && !isAdmin && !isCreator) {
            event.reply("❌ Non hai i permessi per chiudere il ticket.").setEphemeral(true).queue();
            return;
        }

        if (!(event.getChannel() instanceof TextChannel channel)) return;
        if (!ticketService.isOpenTicketChannel(channel)) {
            event.reply("❌ Questo bottone funziona solo nei canali ticket.").setEphemeral(true).queue();
            return;
        }

        event.deferReply(false).queue();

        TicketService.CategoryType type = ticketService.resolveType(channel);
        TicketService.CloseResult result = ticketService.closeTicket(
                event.getGuild(), channel, event.getUser(), type);
        if (result == TicketService.CloseResult.ALREADY_CLOSING) {
            event.getHook().sendMessage("ℹ️ Il ticket è già in chiusura.").queue();
            return;
        }
        if (result == TicketService.CloseResult.FAILED) {
            event.getHook().sendMessage("❌ Il transcript non è stato salvato o la chiusura non è riuscita. Il canale resta aperto; contatta un admin.")
                    .queue();
            return;
        }

        event.getHook().sendMessage("✅ Ticket chiuso. Il canale verrà eliminato tra 5 secondi.").queue();
        ticketService.scheduleDelete(channel, 5);
    }

    private void handleTicketConfig(ButtonInteractionEvent event) {
        if (!event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            event.reply("❌ Solo gli amministratori possono configurare i ticket.")
                    .setEphemeral(true).queue();
            return;
        }
        String section = event.getComponentId().substring("ticketconfig:".length());
        if (section.equals("add")) {
            Modal modal = Modal.create("ticketconfig:add-category", "Nuova categoria ticket")
                    .addComponents(
                            ActionRow.of(TextInput.create("label", "Nome categoria",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(100).build()),
                            ActionRow.of(TextInput.create("emoji", "Emoji",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(40).build()),
                            ActionRow.of(TextInput.create("category_id", "ID categoria Discord",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(20).build()),
                            ActionRow.of(TextInput.create("transcript_channel_id", "ID canale transcript",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(20).build()),
                            ActionRow.of(TextInput.create("questions", "Domande pre-ticket separate da ;",
                                    TextInputStyle.PARAGRAPH).setRequired(false).setMaxLength(4000).build()))
                    .build();
            event.replyModal(modal).queue();
            return;
        }
        if (section.equals("manage")) {
            try {
                var categories = Bot.get().tickets().listCategories(event.getGuild().getId());
                if (categories.isEmpty()) {
                    event.reply("ℹ️ Nessuna categoria personalizzata configurata.")
                            .setEphemeral(true).queue();
                    return;
                }
                StringSelectMenu.Builder menu = StringSelectMenu.create("ticketconfig:manage-select")
                        .setPlaceholder("Scegli una categoria da modificare...")
                        .setMinValues(1).setMaxValues(1);
                for (var category : categories) {
                    menu.addOption(category.label(), category.key(), null,
                            net.dv8tion.jda.api.entities.emoji.Emoji.fromFormatted(category.emoji()));
                }
                event.reply("⚙️ Seleziona una categoria da modificare o disattivare:")
                        .setEphemeral(true)
                        .addComponents(ActionRow.of(menu.build()))
                        .queue();
            } catch (Exception error) {
                event.reply("❌ Impossibile leggere le categorie.")
                        .setEphemeral(true).queue();
            }
            return;
        }
        if (section.equals("general")) {
            String staffRoleId = "";
            String logChannelId = "";
            String archiveEnabled = "true";
            String dmEnabled = "true";
            String inactiveHours = "168";
            try {
                staffRoleId = Bot.get().tickets().getSetting(event.getGuild().getId(), "staff_role_id")
                        .orElse("");
                logChannelId = Bot.get().tickets().getSetting(event.getGuild().getId(), "log_channel_id")
                        .orElse("");
                archiveEnabled = Bot.get().tickets().getSetting(event.getGuild().getId(), "archive_enabled")
                        .orElse("true");
                dmEnabled = Bot.get().tickets().getSetting(event.getGuild().getId(), "dm_enabled")
                        .orElse("true");
                inactiveHours = Bot.get().tickets().getSetting(event.getGuild().getId(), "inactive_hours")
                        .orElse("168");
            } catch (Exception ignored) {
            }
            Modal modal = Modal.create("ticketconfig:save:general", "Configurazione generale ticket")
                    .addComponents(
                            ActionRow.of(withValue(TextInput.create("staff_role_id", "ID ruolo staff",
                                    TextInputStyle.SHORT).setRequired(false).setMaxLength(20), staffRoleId).build()),
                            ActionRow.of(withValue(TextInput.create("log_channel_id", "ID canale log",
                                    TextInputStyle.SHORT).setRequired(false).setMaxLength(20), logChannelId).build()),
                            ActionRow.of(withValue(TextInput.create("archive_enabled", "Archivio messaggi (true/false)",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(5), archiveEnabled).build()),
                            ActionRow.of(withValue(TextInput.create("dm_enabled", "Ticket via DM (true/false)",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(5), dmEnabled).build()),
                            ActionRow.of(withValue(TextInput.create("inactive_hours", "Ore inattività prima chiusura",
                                    TextInputStyle.SHORT).setRequired(true).setMaxLength(6), inactiveHours).build()))
                    .build();
            event.replyModal(modal).queue();
            return;
        }

        String label = switch (section) {
            case "support" -> "Supporto Generale";
            case "report" -> "Report User";
            case "minecraft" -> "Supporto Minecraft";
            default -> "Altro";
        };
        String emoji = section.equals("support") ? "📩" :
                section.equals("report") ? "⚠️" :
                        section.equals("minecraft") ? "⛏️" : "❓";
        String categoryId = "";
        String transcriptId = "";
        String questions = "";
        String key = switch (section) {
            case "support" -> "supporto_generale";
            case "report" -> "report_user";
            case "minecraft" -> "supporto_minecraft";
            default -> "altro";
        };
        try {
            var configured = Bot.get().tickets().findCategory(event.getGuild().getId(), key);
            if (configured.isPresent()) {
                label = configured.get().label();
                emoji = configured.get().emoji();
                categoryId = configured.get().discordCategoryId();
                transcriptId = configured.get().transcriptChannelId();
            }
            questions = Bot.get().tickets().getSetting(event.getGuild().getId(), "questions:" + key)
                    .orElse("");
        } catch (Exception ignored) {
        }
        Modal modal = Modal.create("ticketconfig:save:" + section, "Categoria " + label)
                .addComponents(
                        ActionRow.of(withValue(TextInput.create("label", "Nome categoria",
                                TextInputStyle.SHORT).setRequired(true).setMaxLength(100), label).build()),
                        ActionRow.of(withValue(TextInput.create("emoji", "Emoji",
                                TextInputStyle.SHORT).setRequired(true).setMaxLength(40), emoji).build()),
                        ActionRow.of(withValue(TextInput.create("category_id", "ID categoria Discord",
                                TextInputStyle.SHORT).setRequired(true).setMaxLength(20), categoryId).build()),
                        ActionRow.of(withValue(TextInput.create("transcript_channel_id", "ID canale transcript",
                                TextInputStyle.SHORT).setRequired(true).setMaxLength(20), transcriptId).build()),
                        ActionRow.of(withValue(TextInput.create("questions", "Domande pre-ticket separate da ;",
                                TextInputStyle.PARAGRAPH).setRequired(false).setMaxLength(4000), questions).build()))
                .build();
        event.replyModal(modal).queue();
    }

    private static TextInput.Builder withValue(TextInput.Builder builder, String value) {
        if (value != null && !value.isBlank()) {
            builder.setValue(value);
        }
        return builder;
    }

    private void handleTicketControl(ButtonInteractionEvent event) {
        Member member = event.getMember();
        String staffRoleId = TicketService.getConfiguredStaffRoleId(event.getGuild().getId());
        boolean isStaff = staffRoleId != null && !staffRoleId.isBlank()
                && member.getRoles().stream().anyMatch(role -> role.getId().equals(staffRoleId));
        boolean isAdmin = member.hasPermission(Permission.ADMINISTRATOR);
        if (!isStaff && !isAdmin) {
            event.reply("❌ Solo lo staff può gestire il ticket.")
                    .setEphemeral(true).queue();
            return;
        }
        if (!(event.getChannel() instanceof TextChannel channel)) return;
        if (!ticketService.isOpenTicketChannel(channel)) {
            event.reply("❌ Questo controllo è disponibile solo nei ticket aperti.")
                    .setEphemeral(true).queue();
            return;
        }

        if (event.getComponentId().equals("ticket:claim-button")) {
            event.deferReply(true).queue();
            if (ticketService.claimTicket(channel, member)) {
                event.getHook().sendMessage("✅ Ticket preso in gestione da " + member.getAsMention() + ".")
                        .setEphemeral(false).queue();
            } else {
                event.getHook().sendMessage("❌ Impossibile prendere in gestione il ticket.")
                        .setEphemeral(true).queue();
            }
        } else if (event.getComponentId().equals("ticket:release-button")) {
            event.deferReply(true).queue();
            if (ticketService.releaseTicket(channel)) {
                event.getHook().sendMessage("✅ Ticket rilasciato dallo staff.")
                        .setEphemeral(false).queue();
            } else {
                event.getHook().sendMessage("❌ Impossibile rilasciare il ticket.")
                        .setEphemeral(true).queue();
            }
        } else if (event.getComponentId().equals("ticket:transcript-button")) {
            TicketService.CategoryType type = ticketService.resolveType(channel);
            event.deferReply(true).queue();
            if (ticketService.sendTranscript(event.getGuild(), channel, type)) {
                event.getHook().sendMessage("✅ Transcript inviato nel canale configurato.")
                        .setEphemeral(true).queue();
            } else {
                event.getHook().sendMessage("❌ Transcript non disponibile o invio fallito.")
                        .setEphemeral(true).queue();
            }
        }
    }
}