package com.apexjungle.services;

import com.apexjungle.database.model.Giveaway;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

import java.awt.Color;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/** Embed e pulsanti dei giveaway. */
public final class GiveawayEmbeds {

    /** Seguiti dall'ID del giveaway. */
    public static final String JOIN_PREFIX = "giveaway:join:";
    public static final String LEAVE_PREFIX = "giveaway:leave:";

    private GiveawayEmbeds() {}

    static EmbedBuilder active(Giveaway giveaway, int entries) {
        return base("🎉 " + giveaway.prize(), giveaway.id(), ModerationEmbeds.BLUE)
                .setDescription("Premi **Partecipa** per iscriverti.")
                .addField("Scadenza", "<t:" + giveaway.endAt() + ":f> (<t:" + giveaway.endAt() + ":R>)", false)
                .addField("Vincitori", String.valueOf(giveaway.winners()), true)
                .addField("Partecipanti", String.valueOf(entries), true)
                .addField("Organizzato da", "<@" + giveaway.hostId() + ">", true);
    }

    static EmbedBuilder ended(Giveaway giveaway, List<String> winners, int entries) {
        return base("🎉 " + giveaway.prize(), giveaway.id(), winners.isEmpty()
                ? ModerationEmbeds.ORANGE : ModerationEmbeds.GREEN)
                .setDescription("Giveaway concluso.")
                .addField("Concluso", "<t:" + giveaway.endAt() + ":f>", false)
                .addField("Vincitori", winners.isEmpty() ? "Nessuno" : mentions(winners), false)
                .addField("Partecipanti", String.valueOf(entries), true)
                .addField("Organizzato da", "<@" + giveaway.hostId() + ">", true);
    }

    static EmbedBuilder result(Giveaway giveaway, List<String> winners) {
        return winners.isEmpty()
                ? base("Giveaway concluso", giveaway.id(), ModerationEmbeds.ORANGE).setDescription(
                        "Nessun partecipante valido per **" + giveaway.prize() + "**.")
                : base("Giveaway concluso", giveaway.id(), ModerationEmbeds.GREEN).setDescription(
                        (winners.size() == 1 ? "Vince " : "Vincono ") + "**" + giveaway.prize() + "**: "
                                + mentions(winners) + "!");
    }

    static EmbedBuilder reroll(Giveaway giveaway, List<String> winners) {
        return base("Nuova estrazione", giveaway.id(), ModerationEmbeds.GREEN).setDescription(
                (winners.size() == 1 ? "Nuovo vincitore" : "Nuovi vincitori") + " di **" + giveaway.prize()
                        + "**: " + mentions(winners) + "!");
    }

    public static EmbedBuilder confirmation(String title, long giveawayId) {
        return base("✅ " + title, giveawayId, ModerationEmbeds.GREEN);
    }

    static ActionRow joinButton(long giveawayId, boolean open) {
        return ActionRow.of(Button.primary(JOIN_PREFIX + giveawayId, open ? "Partecipa" : "Concluso")
                .withDisabled(!open));
    }

    public static ActionRow leaveButton(String giveawayId) {
        return ActionRow.of(Button.secondary(LEAVE_PREFIX + giveawayId, "Ritirati"));
    }

    public static String mentions(List<String> userIds) {
        return userIds.stream().map(id -> "<@" + id + ">").collect(Collectors.joining(", "));
    }

    private static EmbedBuilder base(String title, long giveawayId, Color color) {
        return new EmbedBuilder().setTitle(title).setColor(color).setTimestamp(Instant.now())
                .setFooter("ApexJungle • Giveaway #" + giveawayId);
    }
}
