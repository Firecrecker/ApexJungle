package com.apexjungle.commands.giveaway;

import com.apexjungle.Bot;
import com.apexjungle.commands.AbstractCommand;
import com.apexjungle.services.ConfigurationException;
import com.apexjungle.services.DurationParser;
import com.apexjungle.services.GiveawayEmbeds;
import com.apexjungle.services.GiveawayService;
import net.dv8tion.jda.api.EmbedBuilder;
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
import java.time.Duration;

public class GiveawayCommand extends AbstractCommand {

    private static final Logger log = LoggerFactory.getLogger(GiveawayCommand.class);

    @Override public String name() { return "giveaway"; }
    @Override public String description() { return "Crea e gestisce i giveaway"; }
    @Override public String category() { return "Giveaway"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setGuildOnly(true)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.MANAGE_SERVER))
                .addSubcommands(
                        new SubcommandData("create", "Pubblica un nuovo giveaway").addOptions(
                                new OptionData(OptionType.STRING, "premio", "Premio in palio", true)
                                        .setMaxLength(GiveawayService.MAX_PRIZE_LENGTH),
                                new OptionData(OptionType.STRING, "durata",
                                        "Da 1m a 28d, es. 30m, 12h, 7d, 1d12h", true),
                                countOption("vincitori", "Numero di vincitori (predefinito: 1)"),
                                new OptionData(OptionType.CHANNEL, "canale", "Predefinito: questo canale", false)
                                        .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS)),
                        new SubcommandData("end", "Conclude subito un giveaway ed estrae i vincitori")
                                .addOptions(idOption()),
                        new SubcommandData("reroll", "Estrae altri vincitori di un giveaway concluso")
                                .addOptions(idOption(), countOption("numero",
                                        "Quanti nuovi vincitori estrarre (predefinito: 1)")));
    }

    private static OptionData idOption() {
        return new OptionData(OptionType.INTEGER, "id", "Numero indicato in fondo al giveaway", true)
                .setMinValue(1);
    }

    private static OptionData countOption(String name, String description) {
        return new OptionData(OptionType.INTEGER, name, description, false)
                .setRequiredRange(1, GiveawayService.MAX_WINNERS);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Member staff = event.getMember();
        if (event.getGuild() == null || staff == null) {
            error(event, "Comando disponibile solo nei server."); return;
        }
        if (!staff.hasPermission(Permission.MANAGE_SERVER)) {
            error(event, "Ti serve il permesso **Gestisci server**."); return;
        }
        event.deferReply(true).queue();
        try {
            replyEphemeral(event, run(event, staff));
        } catch (ConfigurationException refused) {
            error(event, refused.getMessage());
        } catch (SQLException databaseError) {
            log.error("Errore database in /{}", name(), databaseError);
            error(event, "Errore del database: controlla lo stato del giveaway prima di riprovare.");
        } catch (RuntimeException unexpected) {
            log.error("Errore imprevisto in /{}", name(), unexpected);
            error(event, "Errore imprevisto. Controlla i log del bot.");
        }
    }

    private EmbedBuilder run(SlashCommandInteractionEvent event, Member staff)
            throws ConfigurationException, SQLException {
        GiveawayService service = Bot.get().giveaways();
        return switch (event.getSubcommandName()) {
            case "create" -> {
                Duration duration = DurationParser.parse(event.getOption("durata", OptionMapping::getAsString))
                        .orElseThrow(() -> new ConfigurationException(
                                "Durata non valida: usa ad esempio `30m`, `12h` o `7d`, fino a 28 giorni."));
                GuildMessageChannel channel = channelOf(event);
                var giveaway = service.create(staff, channel,
                        event.getOption("premio", OptionMapping::getAsString), duration,
                        event.getOption("vincitori", 1, OptionMapping::getAsInt));
                yield GiveawayEmbeds.confirmation("Giveaway pubblicato", giveaway.id())
                        .setDescription("Canale: " + channel.getAsMention() + "\nID: **" + giveaway.id()
                                + "**\nScadenza: <t:" + giveaway.endAt() + ":R>");
            }
            case "end" -> describe("Giveaway concluso", service.end(staff, idOf(event)));
            case "reroll" -> describe("Nuova estrazione completata", service.reroll(staff, idOf(event),
                    event.getOption("numero", 1, OptionMapping::getAsInt)));
            default -> throw new ConfigurationException("Sottocomando non riconosciuto.");
        };
    }

    private static GuildMessageChannel channelOf(SlashCommandInteractionEvent event) throws ConfigurationException {
        OptionMapping option = event.getOption("canale");
        if (option != null) return option.getAsChannel().asGuildMessageChannel();
        if (event.getChannelType() != ChannelType.TEXT && event.getChannelType() != ChannelType.NEWS) {
            throw new ConfigurationException("Qui non si può pubblicare un giveaway: indica un canale testuale.");
        }
        return event.getGuildChannel();
    }

    private static long idOf(SlashCommandInteractionEvent event) {
        return event.getOption("id", OptionMapping::getAsLong);
    }

    private static EmbedBuilder describe(String title, GiveawayService.Result result) {
        return GiveawayEmbeds.confirmation(title, result.giveaway().id()).setDescription(
                "Vincitori: " + (result.winners().isEmpty() ? "nessun partecipante valido"
                        : GiveawayEmbeds.mentions(result.winners()))
                        + (result.problem() == null ? ""
                        : "\n\n⚠️ Risultato salvato ma non annunciato: " + result.problem()));
    }
}
