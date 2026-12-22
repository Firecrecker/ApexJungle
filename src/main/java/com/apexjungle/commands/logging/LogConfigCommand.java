package com.apexjungle.commands.logging;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.database.model.EventLogSettings;
import com.apexjungle.database.model.LogEventType;
import com.apexjungle.services.EventLogEmbeds;
import com.apexjungle.services.EventLogService;
import com.apexjungle.services.ConfigurationException;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.ChannelType;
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
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class LogConfigCommand extends AbstractCommand {

    private static final Logger log = LoggerFactory.getLogger(LogConfigCommand.class);

    @Override public String name() { return "logconfig"; }
    @Override public String description() { return "Configura i log degli eventi del server"; }
    @Override public String category() { return "Logging"; }

    @Override
    public SlashCommandData build() {
        OptionData type = new OptionData(OptionType.STRING, "tipo", "Evento da configurare", true);
        for (LogEventType value : LogEventType.values()) type.addChoice(value.label, value.name());
        return Commands.slash(name(), description())
                .setGuildOnly(true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR))
                .addSubcommands(
                        new SubcommandData("canale", "Imposta il canale dei log e attiva il logging")
                                .addOptions(new OptionData(OptionType.CHANNEL, "canale", "Canale dei log", true)
                                        .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS)),
                        new SubcommandData("evento", "Attiva o disattiva un tipo di evento")
                                .addOptions(type,
                                        new OptionData(OptionType.BOOLEAN, "attivo", "Registrare l'evento?", true)),
                        new SubcommandData("contenuti", "Mostra o nasconde testo e allegati dei messaggi")
                                .addOptions(new OptionData(OptionType.BOOLEAN, "attivo",
                                        "Includere testo e nomi degli allegati?", true)),
                        new SubcommandData("mostra", "Mostra la configurazione attuale"),
                        new SubcommandData("disattiva", "Disattiva tutti i log degli eventi"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Member administrator = event.getMember();
        if (event.getGuild() == null || administrator == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        if (!administrator.hasPermission(Permission.ADMINISTRATOR)) {
            error(event, "Solo un amministratore può usare questo comando."); return;
        }
        event.deferReply(true).queue();
        try {
            replyEphemeral(event, run(event, administrator));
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

    private EmbedBuilder run(SlashCommandInteractionEvent event, Member administrator)
            throws ConfigurationException, SQLException {
        EventLogService service = Bot.get().eventLog();
        switch (event.getSubcommandName()) {
            case "canale" -> {
                var channel = event.getOption("canale", OptionMapping::getAsChannel).asGuildMessageChannel();
                service.setChannel(administrator, channel);
                return EventLogEmbeds.confirmation("Logging attivato")
                        .setDescription("Gli eventi saranno inviati in " + channel.getAsMention() + "."
                                + formatProblems(service.problems(administrator)));
            }
            case "evento" -> {
                LogEventType type = LogEventType.valueOf(event.getOption("tipo", OptionMapping::getAsString));
                boolean enabled = event.getOption("attivo", OptionMapping::getAsBoolean);
                service.setTypeEnabled(administrator, type, enabled);
                return EventLogEmbeds.confirmation("Evento aggiornato").setDescription("**" + type.label + "**: "
                        + (enabled ? "attivo" : "disattivato") + missingChannelNote(service, administrator));
            }
            case "contenuti" -> {
                boolean enabled = event.getOption("attivo", OptionMapping::getAsBoolean);
                service.setContentIncluded(administrator, enabled);
                return EventLogEmbeds.confirmation("Contenuti aggiornati").setDescription((enabled
                        ? "I log mostreranno testo e nomi degli allegati dei messaggi inviati da ora in poi. "
                                + "Chi vede il canale dei log potrà leggerli."
                        : "I log non mostreranno più testo e allegati.")
                        + missingChannelNote(service, administrator));
            }
            case "mostra" -> {
                return describe(service.settings(administrator), service.problems(administrator));
            }
            case "disattiva" -> {
                service.setChannel(administrator, null);
                return EventLogEmbeds.confirmation("Logging disattivato")
                        .setDescription("Le altre impostazioni sono conservate. "
                                + "Usa `/logconfig canale` per riattivarlo.");
            }
            default -> throw new ConfigurationException("Sottocomando non riconosciuto.");
        }
    }

    private static EmbedBuilder describe(EventLogSettings settings, List<String> problems) {
        String types = Arrays.stream(LogEventType.values())
                .map(type -> (settings.enabledTypes().contains(type) ? "✅ " : "❌ ") + type.label)
                .collect(Collectors.joining("\n"));
        return EventLogEmbeds.info("Configurazione log eventi")
                .setDescription((settings.channelId() == null
                        ? "Logging disattivato: nessun canale impostato."
                        : "Canale: <#" + settings.channelId() + ">")
                        + "\nContenuto dei messaggi: " + (settings.includeContent() ? "incluso" : "escluso")
                        + formatProblems(problems))
                .addField("Eventi", types, false);
    }

    private static String missingChannelNote(EventLogService service, Member administrator)
            throws ConfigurationException, SQLException {
        return service.settings(administrator).channelId() != null ? ""
                : "\n\n⚠️ Il logging è disattivato: imposta un canale con `/logconfig canale`.";
    }

    private static String formatProblems(List<String> problems) {
        return problems.isEmpty() ? "" : "\n\n⚠️ " + String.join("\n⚠️ ", problems);
    }
}
