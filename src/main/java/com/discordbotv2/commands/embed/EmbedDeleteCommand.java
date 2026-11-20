package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public class EmbedDeleteCommand extends AbstractCommand {

    @Override public String name() { return "embed-delete"; }
    @Override public String description() { return "Elimina un embed salvato"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed da eliminare", true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();

        try {
            boolean deleted = Bot.get().embeds().delete(event.getGuild().getId(), name);
            if (deleted) {
                success(event, "Embed **" + name + "** eliminato.");
            } else {
                error(event, "Nessun embed con nome `" + name + "`.");
            }
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}