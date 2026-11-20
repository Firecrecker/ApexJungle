package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.Optional;

public class EmbedEditCommand extends AbstractCommand {

    @Override public String name() { return "embed-edit"; }
    @Override public String description() { return "Modifica un campo di un embed esistente"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed", true)
                .addOption(OptionType.STRING, "campo",
                        "Campo: titolo, descrizione, colore, footer, immagine, thumbnail", true)
                .addOption(OptionType.STRING, "valore", "Nuovo valore", true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();
        String campo = event.getOption("campo").getAsString().toLowerCase();
        String valore = event.getOption("valore").getAsString();

        try {
            Optional<EmbedData> opt = Bot.get().embeds().findByName(event.getGuild().getId(), name);
            if (opt.isEmpty()) {
                error(event, "Nessun embed con nome `" + name + "`.");
                return;
            }
            EmbedData o = opt.get();
            EmbedData n;

            switch (campo) {
                case "titolo" -> n = new EmbedData(o.id(), o.guildId(), o.name(), valore, o.description(), o.color(), o.footer(), o.thumbnail(), o.image(), o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                case "descrizione" -> n = new EmbedData(o.id(), o.guildId(), o.name(), o.title(), valore, o.color(), o.footer(), o.thumbnail(), o.image(), o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                case "colore" -> n = new EmbedData(o.id(), o.guildId(), o.name(), o.title(), o.description(), valore, o.footer(), o.thumbnail(), o.image(), o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                case "footer" -> n = new EmbedData(o.id(), o.guildId(), o.name(), o.title(), o.description(), o.color(), valore, o.thumbnail(), o.image(), o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                case "immagine" -> n = new EmbedData(o.id(), o.guildId(), o.name(), o.title(), o.description(), o.color(), o.footer(), o.thumbnail(), valore, o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                case "thumbnail" -> n = new EmbedData(o.id(), o.guildId(), o.name(), o.title(), o.description(), o.color(), o.footer(), valore, o.image(), o.authorName(), o.authorIcon(), o.timestamp(), o.fieldsJson(), o.buttonsJson(), o.createdBy(), o.createdAt());
                default -> {
                    error(event, "Campo non valido. Usa: titolo, descrizione, colore, footer, immagine, thumbnail.");
                    return;
                }
            }

            Bot.get().embeds().update(n);
            success(event, "Embed **" + name + "** aggiornato (campo `" + campo + "`).");
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}