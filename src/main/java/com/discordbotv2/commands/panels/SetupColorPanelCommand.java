package com.discordbotv2.commands.panels;

import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.modals.Modal;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;

public class SetupColorPanelCommand extends AbstractCommand {

    @Override public String name() { return "setup_colori"; }
    @Override public String description() { return "Configura il pannello scelta colore (solo amministratori)"; }
    @Override public String category() { return "Ruoli"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            error(event, "Questo comando può essere usato solo nei server.");
            return;
        }
        if (event.getMember() == null ||
                (!event.getMember().hasPermission(Permission.ADMINISTRATOR)
                        && !event.getMember().hasPermission(Permission.MANAGE_ROLES))) {
            error(event, "Permessi insufficienti.");
            return;
        }

        TextInput options = TextInput.create(
                        "color_options",
                        "Opzioni colori",
                        TextInputStyle.PARAGRAPH)
                .setRequired(true)
                .setRequiredRange(1, 4000)
                .setPlaceholder("123456789012345678 | Rosso | 🔴\n234567890123456789 | Blu | 🔵")
                .build();

        Modal modal = Modal.create("setup:colors", "Configurazione pannello colori")
                .addComponents(ActionRow.of(options))
                .build();
        event.replyModal(modal).queue();
    }
}
