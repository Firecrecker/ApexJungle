package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.util.List;

public class EmbedListCommand extends AbstractCommand {

    @Override public String name() { return "embed-list"; }
    @Override public String description() { return "Elenca gli embed salvati nel server"; }
    @Override public String category() { return "Embed"; }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        try {
            List<EmbedData> list = Bot.get().embeds().listByGuild(event.getGuild().getId());
            if (list.isEmpty()) {
                replyEphemeral(event, "📭 Nessun embed salvato. Usa `/embed-create` per crearne uno.");
                return;
            }

            EmbedBuilder eb = new EmbedBuilder()
                    .setTitle("📚 Embed salvati (" + list.size() + ")")
                    .setColor(BOT_COLOR);

            StringBuilder sb = new StringBuilder();
            for (EmbedData e : list) {
                sb.append("`").append(e.name()).append("` — *")
                        .append(e.title() == null ? "(senza titolo)" : e.title())
                        .append("*\n");
            }
            eb.setDescription(sb.toString());
            eb.setFooter("by DiscordBotV2");

            replyEphemeral(event, eb);
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}