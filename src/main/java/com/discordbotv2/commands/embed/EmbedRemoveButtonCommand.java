package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import com.google.gson.Gson;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.List;
import java.util.Optional;

public class EmbedRemoveButtonCommand extends AbstractCommand {

    private static final Gson GSON = new Gson();

    @Override public String name() { return "embed-removebutton"; }
    @Override public String description() { return "Rimuove un bottone da un embed (per indice)"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed", true)
                .addOption(OptionType.INTEGER, "indice", "Numero del bottone da rimuovere (1-5)", true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();
        int index = event.getOption("indice").getAsInt() - 1;

        try {
            Optional<EmbedData> opt = Bot.get().embeds().findByName(event.getGuild().getId(), name);
            if (opt.isEmpty()) {
                error(event, "Nessun embed con nome `" + name + "`.");
                return;
            }
            EmbedData o = opt.get();

            List<EmbedAddButtonCommand.LinkButton> buttons =
                    EmbedAddButtonCommand.parseButtons(o.buttonsJson());

            if (index < 0 || index >= buttons.size()) {
                error(event, "Indice non valido. Bottoni attuali: " + buttons.size() +
                        ". Usa `/embed-buttons nome:" + name + "` per vederli.");
                return;
            }

            buttons.remove(index);
            String json = buttons.isEmpty() ? null : GSON.toJson(buttons);

            EmbedData updated = new EmbedData(
                    o.id(), o.guildId(), o.name(),
                    o.title(), o.description(), o.color(), o.footer(),
                    o.thumbnail(), o.image(), o.authorName(), o.authorIcon(),
                    o.timestamp(), o.fieldsJson(), json,
                    o.createdBy(), o.createdAt()
            );

            Bot.get().embeds().update(updated);
            success(event, "Bottone rimosso. Rimasti: " + buttons.size() + "/5.");
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}