package com.apexjungle.services;

import com.apexjungle.database.model.WelcomeFeature;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;

import java.awt.Color;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Embed di benvenuto, uscita e configurazione, con footer e colori comuni. */
public final class WelcomeEmbeds {

    private static final String FOOTER = "ApexJungle • Benvenuto";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(user|server|membercount)}");

    private WelcomeEmbeds() {}

    public static String defaultMessage(WelcomeFeature feature) {
        return feature == WelcomeFeature.GOODBYE
                ? "**{user}** ha lasciato {server}. Ora siamo in {membercount}."
                : "Ciao {user}, benvenuto su **{server}**! Ora siamo in {membercount}.";
    }

    /** @param template null per usare il messaggio predefinito */
    static EmbedBuilder message(WelcomeFeature feature, String template, Guild guild, User user) {
        boolean goodbye = feature == WelcomeFeature.GOODBYE;
        // La menzione di chi è uscito può apparire come un semplice ID.
        String name = goodbye ? MarkdownSanitizer.escape(user.getName()) : "<@" + user.getId() + ">";
        String text = fill(template == null ? defaultMessage(feature) : template, name, guild);
        return base(goodbye ? "Arrivederci!" : "Benvenuto!",
                goodbye ? ModerationEmbeds.ORANGE : ModerationEmbeds.GREEN).setDescription(text);
    }

    public static EmbedBuilder info(String title) { return base(title, ModerationEmbeds.BLUE); }
    public static EmbedBuilder confirmation(String title) { return base("✅ " + title, ModerationEmbeds.GREEN); }

    /** Sostituzione in un solo passaggio: un nome che contiene un segnaposto resta invariato. */
    private static String fill(String template, String user, Guild guild) {
        String text = PLACEHOLDER.matcher(template).replaceAll(match -> Matcher.quoteReplacement(
                switch (match.group(1)) {
                    case "user" -> user;
                    case "server" -> MarkdownSanitizer.escape(guild.getName());
                    default -> String.valueOf(guild.getMemberCount());
                }));
        return text.length() <= MessageEmbed.DESCRIPTION_MAX_LENGTH ? text
                : text.substring(0, MessageEmbed.DESCRIPTION_MAX_LENGTH - 1) + "…";
    }

    private static EmbedBuilder base(String title, Color color) {
        return new EmbedBuilder().setTitle(title).setColor(color).setTimestamp(Instant.now()).setFooter(FOOTER);
    }
}
