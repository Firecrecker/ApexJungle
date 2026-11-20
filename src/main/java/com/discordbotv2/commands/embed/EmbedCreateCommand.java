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

public class EmbedCreateCommand extends AbstractCommand {

    @Override public String name() { return "embed-create"; }
    @Override public String description() { return "Crea e salva un embed nel database"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Identificativo (senza spazi)", true)
                .addOption(OptionType.STRING, "titolo", "Titolo dell'embed", true)
                .addOption(OptionType.STRING, "descrizione", "Testo principale", true)
                .addOption(OptionType.STRING, "colore", "Colore HEX (es. #029602)", false)
                .addOption(OptionType.STRING, "footer", "Testo del footer", false)
                .addOption(OptionType.STRING, "immagine", "URL immagine grande", false)
                .addOption(OptionType.ATTACHMENT, "immagine_file", "Immagine grande (allegato)", false)
                .addOption(OptionType.STRING, "thumbnail", "URL thumbnail (piccola)", false)
                .addOption(OptionType.ATTACHMENT, "thumbnail_file", "Thumbnail (allegato)", false)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase().replaceAll("\\s+", "-");
        String title = event.getOption("titolo").getAsString();
        String description = event.getOption("descrizione").getAsString();
        String color = optStr(event, "colore", "#029602");
        String footer = optStr(event, "footer", null);
        String image = resolveUrl(event, "immagine", "immagine_file");
        String thumbnail = resolveUrl(event, "thumbnail", "thumbnail_file");

        try {
            if (Bot.get().embeds().findByName(event.getGuild().getId(), name).isPresent()) {
                error(event, "Esiste già un embed chiamato `" + name + "`.");
                return;
            }

            EmbedData data = new EmbedData(
                    0L, event.getGuild().getId(), name,
                    title, description, color, footer,
                    thumbnail, image,
                    null, null, false, null, null,
                    event.getUser().getId(),
                    System.currentTimeMillis() / 1000L
            );

            long id = Bot.get().embeds().create(data);
            success(event, "Embed **" + name + "** creato (ID `" + id + "`).\nUsa `/embed-send nome:" + name + "` per inviarlo.");
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }

    private String optStr(SlashCommandInteractionEvent e, String key, String def) {
        var opt = e.getOption(key);
        return (opt == null || opt.getAsString().isBlank()) ? def : opt.getAsString();
    }

    private String resolveUrl(SlashCommandInteractionEvent e, String urlKey, String fileKey) {
        var fileOpt = e.getOption(fileKey);
        if (fileOpt != null) {
            var att = fileOpt.getAsAttachment();
            return att.getUrl();
        }
        var urlOpt = e.getOption(urlKey);
        return (urlOpt == null || urlOpt.getAsString().isBlank()) ? null : urlOpt.getAsString();
    }
}