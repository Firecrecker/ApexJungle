package com.apexjungle.services;

import com.apexjungle.services.MessageCache.CachedMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;

import java.awt.Color;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

/** Embed dei log eventi, tutti con footer, timestamp e colori comuni. */
public final class EventLogEmbeds {

    private static final String FOOTER = "ApexJungle • Log eventi";
    private static final String UNAVAILABLE = "*Contenuto non disponibile: il messaggio non era in memoria.*";
    private static final String CONTENT_OFF = "*Registrazione dei contenuti disattivata.*";

    /** Limiti che mantengono ogni embed sotto i 6000 caratteri consentiti da Discord. */
    private static final int DELETED_TEXT = 3_800;
    private static final int EDITED_TEXT = 1_900;
    private static final int BULK_TEXT = 150;
    private static final int BULK_LINES = 10;

    private EventLogEmbeds() {}

    // ---- Messaggi ----

    /** @param message null se il messaggio non era in memoria */
    static EmbedBuilder messageDeleted(String channelId, String messageId, CachedMessage message,
                                       boolean includeContent) {
        EmbedBuilder embed = base("Messaggio eliminato", ModerationEmbeds.RED)
                .setDescription(textOf(message, includeContent, DELETED_TEXT))
                .addField("Autore", message == null ? "Sconosciuto" : user(message.authorId()), true)
                .addField("Canale", channel(channelId), true)
                .addField("ID messaggio", "`" + messageId + "`", true);
        if (includeContent && message != null) addAttachments(embed, "Allegati", message.attachments());
        return embed;
    }

    /** @param before null se il messaggio originale non era in memoria */
    static EmbedBuilder messageEdited(String channelId, String jumpUrl, CachedMessage before,
                                      CachedMessage after, boolean includeContent) {
        EmbedBuilder embed = base("Messaggio modificato", ModerationEmbeds.ORANGE)
                .setDescription(includeContent
                        ? "**Prima**\n" + textOf(before, true, EDITED_TEXT)
                                + "\n\n**Dopo**\n" + textOf(after, true, EDITED_TEXT)
                        : CONTENT_OFF)
                .addField("Autore", user(after.authorId()), true)
                .addField("Canale", channel(channelId), true)
                .addField("Messaggio", "[Vai al messaggio](" + jumpUrl + ")", true);
        if (includeContent && before != null) {
            addAttachments(embed, "Allegati rimossi", before.attachments().stream()
                    .filter(name -> !after.attachments().contains(name)).toList());
        }
        return embed;
    }

    /** @param known messaggi ancora in memoria, in numero minore o uguale a total */
    static EmbedBuilder messagesBulkDeleted(String channelId, int total, List<CachedMessage> known,
                                            boolean includeContent) {
        EmbedBuilder embed = base("Messaggi eliminati in blocco", ModerationEmbeds.RED)
                .addField("Messaggi", String.valueOf(total), true)
                .addField("Canale", channel(channelId), true);
        if (!includeContent) return embed.setDescription(CONTENT_OFF);
        List<CachedMessage> shown = known.stream().filter(message -> message.content() != null)
                .limit(BULK_LINES).toList();
        String text = shown.stream()
                .map(message -> "<@" + message.authorId() + ">: "
                        + textOf(message, true, BULK_TEXT).replaceAll("\\s+", " "))
                .collect(Collectors.joining("\n"));
        if (shown.isEmpty()) text = "*Contenuti non disponibili: i messaggi non erano in memoria.*";
        else if (total > shown.size()) text += "\n…e altri " + (total - shown.size());
        return embed.setDescription(text);
    }

    // ---- Membri ----

    static EmbedBuilder memberJoined(User member, int memberCount) {
        return base("Membro entrato", ModerationEmbeds.GREEN)
                .addField("Utente", user(member.getId()), true)
                .addField("Nome", member.getName(), true)
                .addField("Account creato", "<t:" + member.getTimeCreated().toEpochSecond() + ":R>", true)
                .addField("Membri", String.valueOf(memberCount), true);
    }

    /** Discord non distingue un'uscita volontaria da un'espulsione. */
    static EmbedBuilder memberLeft(User member, int memberCount) {
        return base("Membro uscito o rimosso", ModerationEmbeds.ORANGE)
                .addField("Utente", user(member.getId()), true)
                .addField("Nome", member.getName(), true)
                .addField("Membri", String.valueOf(memberCount), true);
    }

    static EmbedBuilder ban(String userId, String actorId, String reason) {
        return action("Utente bannato", ModerationEmbeds.RED, userId, actorId, reason);
    }

    static EmbedBuilder unban(String userId, String actorId, String reason) {
        return action("Ban revocato", ModerationEmbeds.GREEN, userId, actorId, reason);
    }

    static EmbedBuilder timeoutAdded(String userId, String actorId, String reason, OffsetDateTime until) {
        return action("Timeout applicato", ModerationEmbeds.RED, userId, actorId, reason)
                .addField("Scadenza", "<t:" + until.toEpochSecond() + ":f>", true);
    }

    static EmbedBuilder timeoutRemoved(String userId, String actorId, String reason) {
        return action("Timeout rimosso", ModerationEmbeds.GREEN, userId, actorId, reason);
    }

    static EmbedBuilder nicknameChanged(String userId, String actorId, String before, String after) {
        return action("Nickname modificato", ModerationEmbeds.BLUE, userId, actorId, null)
                .addField("Prima", before == null ? "*Nessuno*" : before, true)
                .addField("Dopo", after == null ? "*Nessuno*" : after, true);
    }

    static EmbedBuilder rolesChanged(String userId, String actorId, List<String> added, List<String> removed) {
        EmbedBuilder embed = action("Ruoli modificati", ModerationEmbeds.BLUE, userId, actorId, null);
        if (!added.isEmpty()) embed.addField("Aggiunti", roles(added), false);
        if (!removed.isEmpty()) embed.addField("Rimossi", roles(removed), false);
        return embed;
    }

    /** @param leftId   canale lasciato, null se è un ingresso
     *  @param joinedId canale raggiunto, null se è un'uscita */
    static EmbedBuilder voiceChanged(String userId, String leftId, String joinedId) {
        String title = leftId == null ? "Ingresso in un canale vocale"
                : joinedId == null ? "Uscita da un canale vocale" : "Cambio di canale vocale";
        EmbedBuilder embed = base(title, ModerationEmbeds.BLUE).addField("Utente", user(userId), true);
        if (leftId != null) embed.addField(joinedId == null ? "Canale" : "Da", channel(leftId), true);
        if (joinedId != null) embed.addField(leftId == null ? "Canale" : "A", channel(joinedId), true);
        return embed;
    }

    // ---- Configurazione ----

    public static EmbedBuilder info(String title) { return base(title, ModerationEmbeds.BLUE); }
    public static EmbedBuilder confirmation(String title) { return base("✅ " + title, ModerationEmbeds.GREEN); }

    // ---- Supporto ----

    private static EmbedBuilder base(String title, Color color) {
        return new EmbedBuilder().setTitle(title).setColor(color).setTimestamp(Instant.now()).setFooter(FOOTER);
    }

    private static EmbedBuilder action(String title, Color color, String userId, String actorId, String reason) {
        EmbedBuilder embed = base(title, color)
                .addField("Utente", user(userId), true)
                .addField("Eseguito da", "0".equals(actorId) ? "Sconosciuto" : user(actorId), true);
        if (reason != null && !reason.isBlank()) embed.addField("Motivo", reason, false);
        return embed;
    }

    private static String textOf(CachedMessage message, boolean includeContent, int limit) {
        if (message == null) return UNAVAILABLE;
        if (!includeContent) return CONTENT_OFF;
        if (message.content() == null) return UNAVAILABLE;
        return message.content().isBlank() ? "*Nessun testo.*" : shorten(message.content(), limit);
    }

    private static void addAttachments(EmbedBuilder embed, String title, List<String> names) {
        if (names.isEmpty()) return;
        embed.addField(title, shorten(String.join("\n", names), MessageEmbed.VALUE_MAX_LENGTH), false);
    }

    private static String roles(List<String> roleIds) {
        String text = roleIds.stream().limit(30).map(id -> "<@&" + id + ">").collect(Collectors.joining(" "));
        return roleIds.size() > 30 ? text + " …e altri " + (roleIds.size() - 30) : text;
    }

    private static String shorten(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
    }

    private static String user(String id) { return "<@" + id + "> (`" + id + "`)"; }
    private static String channel(String id) { return "<#" + id + ">"; }
}
