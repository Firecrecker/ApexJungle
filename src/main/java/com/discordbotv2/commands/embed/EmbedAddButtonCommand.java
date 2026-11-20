package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EmbedAddButtonCommand extends AbstractCommand {

    private static final Gson GSON = new Gson();

    /**
     * Rappresenta un bottone link salvato nell'embed.
     */
    public static class LinkButton {
        public String label;
        public String url;
        public String emoji;

        public LinkButton() {}

        public LinkButton(String label, String url, String emoji) {
            this.label = label;
            this.url = url;
            this.emoji = emoji;
        }
    }

    @Override public String name() { return "embed-addbutton"; }
    @Override public String description() { return "Aggiunge un bottone link a un embed"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed", true)
                .addOption(OptionType.STRING, "testo", "Testo del bottone", true)
                .addOption(OptionType.STRING, "url", "URL di destinazione", true)
                .addOption(OptionType.STRING, "emoji", "Emoji (opzionale, es. 🎮 o <:nome:id>)", false)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();
        String label = event.getOption("testo").getAsString();
        String url = event.getOption("url").getAsString();
        String emoji = event.getOption("emoji") != null ? event.getOption("emoji").getAsString() : null;

        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            error(event, "L'URL deve iniziare con `http://` o `https://`.");
            return;
        }

        try {
            Optional<EmbedData> opt = Bot.get().embeds().findByName(event.getGuild().getId(), name);
            if (opt.isEmpty()) {
                error(event, "Nessun embed con nome `" + name + "`.");
                return;
            }
            EmbedData o = opt.get();

            List<LinkButton> buttons = parseButtons(o.buttonsJson());
            if (buttons.size() >= 5) {
                error(event, "Un embed può avere massimo 5 bottoni. Rimuovine uno prima.");
                return;
            }

            buttons.add(new LinkButton(label, url, emoji));
            String json = GSON.toJson(buttons);

            EmbedData updated = new EmbedData(
                    o.id(), o.guildId(), o.name(),
                    o.title(), o.description(), o.color(), o.footer(),
                    o.thumbnail(), o.image(), o.authorName(), o.authorIcon(),
                    o.timestamp(), o.fieldsJson(), json,
                    o.createdBy(), o.createdAt()
            );

            Bot.get().embeds().update(updated);
            success(event, "Bottone aggiunto a **" + name + "** (" + buttons.size() + "/5).");
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }

    /**
     * Legge la lista di bottoni dal JSON salvato nel DB.
     */
    public static List<LinkButton> parseButtons(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            List<LinkButton> list = GSON.fromJson(json, new TypeToken<List<LinkButton>>(){}.getType());
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}