package com.apexjungle.commands.ai;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.database.model.AiSettings;
import com.apexjungle.services.AiService;
import com.apexjungle.services.ConfigurationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;

public class AiCommand extends AbstractCommand {

    private static final Logger log = LoggerFactory.getLogger(AiCommand.class);

    @Override public String name() { return "ai"; }
    @Override public String description() { return "Configura le risposte dell'IA quando il bot viene taggato"; }
    @Override public String category() { return "IA"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setGuildOnly(true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR))
                .addSubcommands(
                        new SubcommandData("attiva", "Attiva le risposte dell'IA"),
                        new SubcommandData("disattiva", "Disattiva le risposte dell'IA"),
                        new SubcommandData("canale", "Limita l'IA a un canale, o la consente in tutti")
                                .addOptions(new OptionData(OptionType.CHANNEL, "canale",
                                        "Vuoto per tutti i canali", false)
                                        .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS)),
                        new SubcommandData("limite", "Imposta quante risposte dare al giorno")
                                .addOptions(new OptionData(OptionType.INTEGER, "risposte",
                                        "Risposte al giorno in questo server", true)
                                        .setRequiredRange(1, AiService.MAX_DAILY_LIMIT)),
                        new SubcommandData("mostra", "Mostra la configurazione attuale"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Member administrator = event.getMember();
        if (event.getGuild() == null || administrator == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        event.deferReply(true).queue();
        try {
            success(event, run(event, administrator));
        } catch (ConfigurationException refused) {
            error(event, refused.getMessage());
        } catch (SQLException databaseError) {
            log.error("Errore database in /{}", name(), databaseError);
            error(event, "Errore del database: configurazione non modificata.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto in /{}", name(), unexpected);
            error(event, "Errore imprevisto. Controlla i log del bot.");
        }
    }

    private String run(SlashCommandInteractionEvent event, Member administrator)
            throws ConfigurationException, SQLException {
        AiService service = Bot.get().ai();
        switch (event.getSubcommandName()) {
            case "attiva" -> {
                service.setEnabled(administrator, true);
                return "IA attiva: risponde a chi tagga il bot. Il messaggio, e quello a cui eventualmente "
                        + "risponde, vengono inviati al servizio di IA esterno: avvisa i membri.";
            }
            case "disattiva" -> {
                service.setEnabled(administrator, false);
                return "IA disattivata.";
            }
            case "canale" -> {
                var option = event.getOption("canale", OptionMapping::getAsChannel);
                GuildMessageChannel channel = option == null ? null : option.asGuildMessageChannel();
                service.setChannel(administrator, channel);
                return channel == null ? "L'IA può rispondere in tutti i canali, tranne i ticket."
                        : "L'IA risponderà solo in " + channel.getAsMention() + ".";
            }
            case "limite" -> {
                int limit = event.getOption("risposte", OptionMapping::getAsInt);
                service.setDailyLimit(administrator, limit);
                return "Limite impostato a " + limit + " risposte al giorno.";
            }
            case "mostra" -> {
                AiSettings settings = service.settings(administrator);
                return "**IA:** " + (settings.enabled() ? "attiva" : "disattivata")
                        + "\n**Canale:** " + (settings.channelId() == null ? "tutti, tranne i ticket"
                        : "<#" + settings.channelId() + ">")
                        + "\n**Risposte di oggi:** " + settings.usedToday() + " su " + settings.dailyLimit();
            }
            default -> throw new ConfigurationException("Sottocomando non riconosciuto.");
        }
    }
}
