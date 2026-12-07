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
        String suggestionsChannel
) {}