package com.discordbotv2.commands.embed;

import com.discordbotv2.Bot;
import com.discordbotv2.commands.AbstractCommand;
import com.discordbotv2.database.model.EmbedData;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.ItemComponent;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

import java.awt.Color;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EmbedSendCommand extends AbstractCommand {

    @Override public String name() { return "embed-send"; }
    @Override public String description() { return "Invia un embed salvato in un canale"; }
    @Override public String category() { return "Embed"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "nome", "Nome dell'embed salvato", true)
                .addOption(OptionType.CHANNEL, "canale", "Canale destinazione (default: corrente)", false)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MESSAGE_MANAGE));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) { error(event, "Solo nei server."); return; }

        String name = event.getOption("nome").getAsString().toLowerCase();

        TextChannel channel;
        if (event.getOption("canale") != null) {
            var ch = event.getOption("canale").getAsChannel();
            if (!(ch instanceof TextChannel tc)) {
                error(event, "Il canale deve essere testuale.");
                return;
            }
            channel = tc;
        } else {
            if (!(event.getChannel() instanceof TextChannel tc)) {
                error(event, "Canale corrente non testuale. Specifica `canale`.");
                return;
            }
            channel = tc;
        }

        if (!event.getGuild().getSelfMember().hasPermission(channel,
                Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND)) {
            error(event, "Non ho il permesso di scrivere in " + channel.getAsMention());
            return;
        }

        try {
            Optional<EmbedData> opt = Bot.get().embeds().findByName(event.getGuild().getId(), name);
            if (opt.isEmpty()) {
                error(event, "Nessun embed con nome `" + name + "`.");
                return;
            }
            EmbedData d = opt.get();

            EmbedBuilder eb = new EmbedBuilder();
            if (d.title() != null) eb.setTitle(d.title());
            if (d.description() != null) eb.setDescription(d.description());
            try {
                eb.setColor(d.color() != null ? Color.decode(d.color()) : BOT_COLOR);
            } catch (Exception ex) {
                eb.setColor(BOT_COLOR);
            }
            String footer = d.footer();
            eb.setFooter(footer == null || footer.isBlank()
                    ? "by La Giungla"
                    : footer + " • by La Giungla");
            if (d.image() != null) eb.setImage(d.image());
            if (d.thumbnail() != null) eb.setThumbnail(d.thumbnail());
            if (d.timestamp()) eb.setTimestamp(Instant.now());

            var msgAction = channel.sendMessageEmbeds(eb.build());

            // Aggiungi i bottoni link
            List<EmbedAddButtonCommand.LinkButton> buttons =
                    EmbedAddButtonCommand.parseButtons(d.buttonsJson());

            if (!buttons.isEmpty()) {
                List<ItemComponent> components = new ArrayList<>();
                for (var b : buttons) {
                    Button btn;
                    if (b.emoji != null && !b.emoji.isBlank()) {
                        try {
                            btn = Button.link(b.url, b.label).withEmoji(Emoji.fromFormatted(b.emoji));
                        } catch (Exception ex) {
                            btn = Button.link(b.url, b.label);
                        }
                    } else {
                        btn = Button.link(b.url, b.label);
                    }
                    components.add(btn);
                }
                msgAction = msgAction.addComponents(ActionRow.of(components));
            }

            msgAction.queue(
                    msg -> success(event, "Embed **" + name + "** inviato in " + channel.getAsMention() +
                            (buttons.isEmpty() ? "." : " (" + buttons.size() + " bottoni).")),
                    err -> error(event, "Errore invio: " + err.getMessage())
            );
        } catch (Exception e) {
            error(event, "Errore: " + e.getMessage());
        }
    }
}