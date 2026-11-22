package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.List;
import java.util.Optional;

public class EmbedButtonsCommand extends AbstractCommand {

    @Override public String name() { return "embed-buttons"; }
    @Override public String description() { return "Elenca i bottoni di un embed"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();

        try {
            Optional<EmbedData> opt = Bot.get().embeds().findByName(event.getGuild().getId(), name);
            if (opt.isEmpty()) {
                error(event, "Nessun embed con nome `" + name + "`.");
                return;
            }

            List<EmbedAddButtonCommand.LinkButton> buttons =
                    EmbedAddButtonCommand.parseButtons(opt.get().buttonsJson());

            if (buttons.isEmpty()) {
                replyEphemeral(event, "📭 Nessun bottone. Usa `/embed-addbutton` per aggiungerne uno.");
                return;
            }

            EmbedBuilder eb = new EmbedBuilder()
                    .setTitle("🔗 Bottoni di `" + name + "`")
                    .setColor(BOT_COLOR);

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < buttons.size(); i++) {
                var b = buttons.get(i);
                sb.append("**").append(i + 1).append(".** ");
                if (b.emoji != null && !b.emoji.isBlank()) sb.append(b.emoji).append(" ");
                sb.append(b.label).append(" → ").append(b.url).append("\n");
            }
            eb.setDescription(sb.toString());
            eb.setFooter("by La Giungla • " + buttons.size() + "/5 bottoni");

            replyEphemeral(event, eb);
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}