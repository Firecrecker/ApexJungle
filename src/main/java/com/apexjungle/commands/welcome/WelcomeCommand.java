package com.apexjungle.commands.welcome;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.database.model.GuildConfig;
import com.apexjungle.database.model.WelcomeFeature;
import com.apexjungle.services.ConfigurationException;
import com.apexjungle.services.WelcomeEmbeds;
import com.apexjungle.services.WelcomeService;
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
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.List;

public class WelcomeCommand extends AbstractCommand {

    private static final Logger log = LoggerFactory.getLogger(WelcomeCommand.class);

    /** Seguito dal nome di WelcomeFeature. */
    public static final String MODAL_PREFIX = "welcome:message:";
    public static final String MODAL_INPUT = "welcome_message";

    @Override public String name() { return "welcome"; }
    @Override public String description() { return "Configura benvenuto, uscita e ruolo automatico"; }
    @Override public String category() { return "Benvenuto"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setGuildOnly(true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR))
                .addSubcommands(
                        new SubcommandData("canale", "Imposta e attiva il canale di benvenuto o di uscita")
                                .addOptions(new OptionData(OptionType.CHANNEL, "canale", "Canale dei messaggi", true)
                                                .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS),
                                        typeOption()),
                        new SubcommandData("messaggio", "Scrive il messaggio di benvenuto o di uscita")
                                .addOptions(typeOption()),
                        new SubcommandData("ruolo", "Imposta e attiva il ruolo dei nuovi membri")
                                .addOptions(new OptionData(OptionType.ROLE, "ruolo", "Ruolo da assegnare", true)),
                        new SubcommandData("attiva", "Riattiva una funzione già configurata")
                                .addOptions(featureOption("Funzione da attivare", true)),
                        new SubcommandData("disattiva", "Disattiva una funzione, o tutte se non specificata")
                                .addOptions(featureOption("Funzione da disattivare", false)),
                        new SubcommandData("test", "Mostra solo a te l'anteprima dei messaggi e i problemi"),
                        new SubcommandData("mostra", "Mostra la configurazione attuale"));
    }

    private static OptionData typeOption() {
        return new OptionData(OptionType.STRING, "tipo", "Benvenuto se non specificato", false)
                .addChoice(WelcomeFeature.WELCOME.label, WelcomeFeature.WELCOME.name())
                .addChoice(WelcomeFeature.GOODBYE.label, WelcomeFeature.GOODBYE.name());
    }

    private static OptionData featureOption(String description, boolean required) {
        OptionData option = new OptionData(OptionType.STRING, "funzione", description, required);
        for (WelcomeFeature feature : WelcomeFeature.values()) option.addChoice(feature.label, feature.name());
        return option;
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
        // Una finestra può essere aperta solo come prima risposta.
        boolean opensModal = "messaggio".equals(event.getSubcommandName());
        if (!opensModal) event.deferReply(true).queue();
        try {
            if (opensModal) openModal(event, administrator);
            else event.getHook().sendMessageEmbeds(run(event, administrator).stream()
                    .map(EmbedBuilder::build).toList()).setEphemeral(true).queue();
        } catch (ConfigurationException refused) {
            error(event, refused.getMessage());
        } catch (SQLException databaseError) {
            log.error("Errore database in /{}", name(), databaseError);
            error(event, "Errore del database: operazione non completata.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto in /{}", name(), unexpected);
            error(event, "Errore imprevisto. Controlla i log del bot.");
        }
    }

    private static void openModal(SlashCommandInteractionEvent event, Member administrator)
            throws ConfigurationException, SQLException {
        WelcomeFeature type = featureOf(event, "tipo", WelcomeFeature.WELCOME);
        GuildConfig config = Bot.get().welcome().settings(administrator);
        event.replyModal(messageModal(type,
                type == WelcomeFeature.GOODBYE ? config.goodbyeMsg() : config.welcomeMsg())).queue();
    }

    /** @param current messaggio attuale, null se è quello predefinito */
    static Modal messageModal(WelcomeFeature type, String current) {
        String text = current == null || current.isBlank() ? WelcomeEmbeds.defaultMessage(type) : current;
        if (text.length() > WelcomeService.MAX_MESSAGE_LENGTH) {
            text = text.substring(0, WelcomeService.MAX_MESSAGE_LENGTH);
        }
        TextInput input = TextInput.create(MODAL_INPUT, "Testo (vuoto = predefinito)", TextInputStyle.PARAGRAPH)
                .setRequired(false)
                .setMaxLength(WelcomeService.MAX_MESSAGE_LENGTH)
                .setPlaceholder("Segnaposto: {user} {server} {membercount}")
                .setValue(text)
                .build();
        return Modal.create(MODAL_PREFIX + type.name(), "Messaggio: " + type.label)
                .addComponents(ActionRow.of(input))
                .build();
    }

    private List<EmbedBuilder> run(SlashCommandInteractionEvent event, Member administrator)
            throws ConfigurationException, SQLException {
        WelcomeService service = Bot.get().welcome();
        switch (event.getSubcommandName()) {
            case "canale" -> {
                WelcomeFeature type = featureOf(event, "tipo", WelcomeFeature.WELCOME);
                var channel = event.getOption("canale", OptionMapping::getAsChannel).asGuildMessageChannel();
                service.setChannel(administrator, type, channel);
                return List.of(WelcomeEmbeds.confirmation(type.label + ": attivo")
                        .setDescription("I messaggi saranno inviati in " + channel.getAsMention()
                                + ".\nUsa `/welcome messaggio` per personalizzare il testo."));
            }
            case "ruolo" -> {
                var role = event.getOption("ruolo", OptionMapping::getAsRole);
                service.setRole(administrator, role);
                return List.of(WelcomeEmbeds.confirmation("Autorole: attivo").setDescription(
                        "I nuovi membri riceveranno " + role.getAsMention()
                                + ". Se il server richiede di accettare le regole, solo dopo averle accettate."));
            }
            case "attiva" -> {
                WelcomeFeature feature = featureOf(event, "funzione", null);
                service.activate(administrator, feature);
                return List.of(WelcomeEmbeds.confirmation(feature.label + ": attivo"));
            }
            case "disattiva" -> {
                WelcomeFeature feature = featureOf(event, "funzione", null);
                service.deactivate(administrator, feature);
                return List.of(WelcomeEmbeds.confirmation(feature == null
                                ? "Tutte le funzioni sono disattivate" : feature.label + ": disattivato")
                        .setDescription("La configurazione è conservata: usa `/welcome attiva` per riprenderla."));
            }
            case "test" -> {
                return List.of(describe("Test del benvenuto", service.settings(administrator),
                                service.problems(administrator)),
                        service.preview(administrator, WelcomeFeature.WELCOME),
                        service.preview(administrator, WelcomeFeature.GOODBYE));
            }
            case "mostra" -> {
                return List.of(describe("Configurazione benvenuto", service.settings(administrator),
                        service.problems(administrator)));
            }
            default -> throw new ConfigurationException("Sottocomando non riconosciuto.");
        }
    }

    private static WelcomeFeature featureOf(SlashCommandInteractionEvent event, String option,
                                            WelcomeFeature fallback) {
        String value = event.getOption(option, OptionMapping::getAsString);
        return value == null ? fallback : WelcomeFeature.valueOf(value);
    }

    private static EmbedBuilder describe(String title, GuildConfig config, List<String> problems) {
        EmbedBuilder embed = WelcomeEmbeds.info(title);
        for (WelcomeFeature feature : WelcomeFeature.values()) {
            String target = config.target(feature);
            String mention = target == null ? "Non configurato"
                    : (feature == WelcomeFeature.AUTOROLE ? "<@&" : "<#") + target + ">";
            embed.addField(feature.label, (config.enabled(feature) ? "✅ " : "❌ ") + mention, true);
        }
        return embed.setDescription(problems.isEmpty() ? "Nessun problema nelle funzioni attive."
                : "⚠️ " + String.join("\n⚠️ ", problems));
    }
}
