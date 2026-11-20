package com.discordbotv2.panels;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.utils.messages.MessageEditData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class PanelService {

    private static final Logger log = LoggerFactory.getLogger(PanelService.class);
    public static final String TYPE_COLORS = "colors";
    public static final String TYPE_GAMES = "games";

    public List<String> validateAndParse(Guild guild, String type, String input,
                                         List<PanelOption> output) {
        List<String> errors = new ArrayList<>();
        if (input == null || input.isBlank()) {
            errors.add("Inserisci almeno una riga nel formato: ID_RUOLO | NOME | EMOJI");
            return errors;
        }

        int maxOptions = type.equals(TYPE_COLORS) ? 25 : 25;
        String[] lines = input.split("\\R");
        int count = 0;
        List<String> roleIds = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isBlank()) continue;
            count++;
            int lineNumber = i + 1;

            if (count > maxOptions) {
                errors.add("Riga " + lineNumber + ": limite Discord superato (" + maxOptions + " opzioni).");
                continue;
            }

            String[] parts = line.split("\\|", -1);
            if (parts.length != 3) {
                errors.add("Riga " + lineNumber + ": formato atteso ID_RUOLO | NOME | EMOJI.");
                continue;
            }

            String roleId = parts[0].trim();
            String label = parts[1].trim();
            String emojiText = parts[2].trim();

            if (!roleId.matches("\\d{17,20}")) {
                errors.add("Riga " + lineNumber + ": l'ID ruolo deve essere numerico e valido.");
                continue;
            }
            if (label.isBlank()) {
                errors.add("Riga " + lineNumber + ": il nome non può essere vuoto.");
                continue;
            }
            if (label.length() > 100) {
                errors.add("Riga " + lineNumber + ": il nome supera i 100 caratteri.");
                continue;
            }
            if (emojiText.isBlank()) {
                errors.add("Riga " + lineNumber + ": l'emoji non può essere vuota.");
                continue;
            }
            if (roleIds.contains(roleId)) {
                errors.add("Riga " + lineNumber + ": ruolo duplicato.");
                continue;
            }

            Role role = guild.getRoleById(roleId);
            if (role == null) {
                errors.add("Riga " + lineNumber + ": ruolo " + roleId + " non trovato nel server.");
                continue;
            }
            if (!canManageRole(guild, role)) {
                errors.add("Riga " + lineNumber + ": il ruolo '" + label +
                        "' non è gestibile dal bot o è sopra il suo ruolo più alto.");
                continue;
            }
            try {
                Emoji.fromFormatted(emojiText);
            } catch (IllegalArgumentException e) {
                errors.add("Riga " + lineNumber + ": emoji non valida o non supportata.");
                continue;
            }

            roleIds.add(roleId);
            output.add(new PanelOption(roleId, label, emojiText, count - 1));
        }

        if (count == 0) {
            errors.add("Inserisci almeno una riga nel formato: ID_RUOLO | NOME | EMOJI");
        }
        return errors;
    }

    public boolean canManageRole(Guild guild, Role role) {
        Member bot = guild.getSelfMember();
        if (!bot.hasPermission(Permission.MANAGE_ROLES)) return false;
        if (role.isManaged() || role.isPublicRole()) return false;
        return bot.canInteract(role);
    }

    public EmbedBuilder buildEmbed(RolePanel panel) {
        String description = panel.description();
        if (description == null || description.isBlank()) {
            description = panel.type().equals(TYPE_COLORS)
                    ? "Scegli un colore dal menu. Puoi possedere un solo colore alla volta."
                    : "Premi i pulsanti per aggiungere o rimuovere i giochi a cui sei interessato.";
        }

        StringBuilder optionsText = new StringBuilder();
        for (PanelOption option : panel.options()) {
            optionsText.append(option.emoji()).append(" **").append(option.label()).append("**\n");
        }
        if (!optionsText.isEmpty()) {
            description += "\n\n" + optionsText;
        }

        return new EmbedBuilder()
                .setTitle(panel.title())
                .setDescription(description)
                .setColor(panel.type().equals(TYPE_COLORS)
                        ? new Color(0x5865F2)
                        : new Color(0x57F287))
                .setFooter("by DiscordBotV2");
    }

    public List<ActionRow> buildComponents(RolePanel panel) {
        List<ActionRow> rows = new ArrayList<>();
        if (panel.type().equals(TYPE_COLORS)) {
            StringSelectMenu.Builder menu = StringSelectMenu.create("panel:colors:" + panel.id())
                    .setPlaceholder("Scegli il tuo colore...")
                    .setMinValues(1)
                    .setMaxValues(1);
            for (PanelOption option : panel.options()) {
                menu.addOption(option.label(), option.roleId(),
                        null,
                        Emoji.fromFormatted(option.emoji()));
            }
            rows.add(ActionRow.of(menu.build()));
            return rows;
        }

        List<Button> currentRow = new ArrayList<>();
        for (PanelOption option : panel.options()) {
            if (currentRow.size() == 5) {
                rows.add(ActionRow.of(currentRow));
                currentRow = new ArrayList<>();
            }
            Button button = Button.secondary(
                            "panel:games:" + panel.id() + ":" + option.roleId(),
                            option.label())
                    .withEmoji(Emoji.fromFormatted(option.emoji()));
            currentRow.add(button);
        }
        if (!currentRow.isEmpty()) {
            rows.add(ActionRow.of(currentRow));
        }
        return rows;
    }

}
