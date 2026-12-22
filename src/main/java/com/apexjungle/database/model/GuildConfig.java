// ===== FILE: src/main/java/com/apexjungle/database/model/GuildConfig.java =====
package com.apexjungle.database.model;

public record GuildConfig(
        String id,
        String prefix,
        String locale,
        String welcomeChannel,
        String welcomeMsg,
        String goodbyeChannel,
        String goodbyeMsg,
        String autoroleId,
        String modlogChannel,
        String ticketCategory,
        String ticketLogChannel,
        String aiChannel,
        String starboardChannel,
        int starboardThreshold,
        String muteRole,
        String levelChannel,
        String suggestionsChannel,
        boolean welcomeEnabled,
        boolean goodbyeEnabled,
        boolean autoroleEnabled
) {
    public boolean enabled(WelcomeFeature feature) {
        return switch (feature) {
            case WELCOME -> welcomeEnabled;
            case GOODBYE -> goodbyeEnabled;
            case AUTOROLE -> autoroleEnabled;
        };
    }

    /** Canale o ruolo configurato per la funzione, null se assente. */
    public String target(WelcomeFeature feature) {
        return switch (feature) {
            case WELCOME -> welcomeChannel;
            case GOODBYE -> goodbyeChannel;
            case AUTOROLE -> autoroleId;
        };
    }
}