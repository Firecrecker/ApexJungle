package com.apexjungle.services;

import com.apexjungle.database.model.CaseStatus;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.database.model.ModerationCase;
import com.apexjungle.database.model.Warning;
import net.dv8tion.jda.api.EmbedBuilder;

import java.awt.Color;
import java.time.Instant;
import java.util.List;

/** Embed della moderazione, tutti con footer, timestamp e colori comuni. */
public final class ModerationEmbeds {

    public static final Color ORANGE = new Color(0xE67E22);
    public static final Color RED = new Color(0xED4245);
    public static final Color GREEN = new Color(0x57F287);
    public static final Color BLUE = new Color(0x5865F2);

    /** Voci mostrate negli elenchi: mantiene la descrizione sotto il limite di Discord. */
    public static final int LIST_LIMIT = 15;

    private static final int LIST_REASON_LENGTH = 100;
    private static final String FOOTER = "ApexJungle • Moderazione";
    private static final String NO_REASON = "Nessun motivo specificato";

    private ModerationEmbeds() {}

    public static EmbedBuilder caseEmbed(ModerationCase moderationCase) {
        ModerationAction action = moderationCase.action();
        EmbedBuilder embed = base(colorOf(action), Instant.ofEpochSecond(moderationCase.createdAt()))
                .setTitle(action.label + " • Case #" + moderationCase.id());
        if (moderationCase.userId() != null) {
            embed.addField("Utente", mention(moderationCase.userId()), true);
        }
        embed.addField("Moderatore", mention(moderationCase.moderatorId()), true);
        if (action == ModerationAction.PURGE) {
            embed.addField("Canale", "<#" + moderationCase.channelId() + ">", true);
        } else if (action != ModerationAction.CLEARWARNS) {
            embed.addField("Motivo",
                    moderationCase.reason() == null ? NO_REASON : moderationCase.reason(), false);
        }
        if (action == ModerationAction.TIMEOUT && moderationCase.durationSeconds() != null) {
            long end = moderationCase.createdAt() + moderationCase.durationSeconds();
            embed.addField("Durata", DurationParser.format(moderationCase.durationSeconds()), true);
            embed.addField("Scadenza prevista", "<t:" + end + ":f>", true);
        }
        if (moderationCase.affectedCount() != null) {
            embed.addField(action == ModerationAction.PURGE ? "Messaggi eliminati" : "Warning revocati",
                    String.valueOf(moderationCase.affectedCount()), true);
        }
        return embed.addField("Stato", statusOf(moderationCase), true);
    }

    public static EmbedBuilder warningsEmbed(String userId, List<Warning> active) {
        StringBuilder text = new StringBuilder("Utente: ").append(mention(userId)).append("\n\n");
        if (active.isEmpty()) text.append("Nessun warning attivo.");
        active.stream().limit(LIST_LIMIT).forEach(warning -> text
                .append("**").append(warning.caseId() == null ? "senza case" : "#" + warning.caseId())
                .append("** • <t:").append(warning.createdAt()).append(":d> • <@")
                .append(warning.moderatorId()).append(">\n")
                .append(shortReason(warning.reason())).append('\n'));
        appendRemaining(text, active.size());
        return info("Warning attivi: " + active.size()).setDescription(text);
    }

    /** @param total numero complessivo di case dell'utente, anche se l'elenco è parziale */
    public static EmbedBuilder historyEmbed(String userId, List<ModerationCase> cases, int total) {
        StringBuilder text = new StringBuilder("Utente: ").append(mention(userId)).append("\n\n");
        if (cases.isEmpty()) text.append("Nessun case registrato.");
        cases.stream().limit(LIST_LIMIT).forEach(entry -> text
                .append("**#").append(entry.id()).append("** ").append(entry.action().label)
                .append(" • <t:").append(entry.createdAt()).append(":d> • ")
                .append(statusOf(entry)).append('\n')
                .append(shortReason(entry.reason())).append('\n'));
        appendRemaining(text, total);
        return info("Storico moderazione: " + total + " case").setDescription(text);
    }

    public static EmbedBuilder info(String title) {
        return base(BLUE, Instant.now()).setTitle(title);
    }

    public static EmbedBuilder confirmation(String title) {
        return base(GREEN, Instant.now()).setTitle("✅ " + title);
    }

    private static EmbedBuilder base(Color color, Instant timestamp) {
        return new EmbedBuilder().setColor(color).setTimestamp(timestamp).setFooter(FOOTER);
    }

    private static Color colorOf(ModerationAction action) {
        return switch (action) {
            case WARN -> ORANGE;
            case TIMEOUT, KICK, BAN -> RED;
            case UNBAN, CLEARWARNS -> GREEN;
            case PURGE -> BLUE;
        };
    }

    private static String statusOf(ModerationCase moderationCase) {
        if (moderationCase.status() == CaseStatus.PENDING) return "Esito non confermato";
        if (moderationCase.status() == CaseStatus.FAILED) return "Fallito";
        if (moderationCase.action() != ModerationAction.WARN || moderationCase.warningActive() == null) {
            return "Completato";
        }
        if (moderationCase.warningActive()) return "Attivo";
        return moderationCase.clearedByCaseId() == null
                ? "Revocato" : "Revocato dal case #" + moderationCase.clearedByCaseId();
    }

    private static String mention(String userId) {
        return "<@" + userId + "> (`" + userId + "`)";
    }

    private static String shortReason(String reason) {
        if (reason == null) return NO_REASON;
        String singleLine = reason.replaceAll("\\s+", " ");
        return singleLine.length() <= LIST_REASON_LENGTH
                ? singleLine : singleLine.substring(0, LIST_REASON_LENGTH - 1) + "…";
    }

    private static void appendRemaining(StringBuilder text, int total) {
        if (total > LIST_LIMIT) {
            text.append("\n…e altri ").append(total - LIST_LIMIT)
                    .append(" meno recenti. Usa `/case` per i dettagli.");
        }
    }
}
