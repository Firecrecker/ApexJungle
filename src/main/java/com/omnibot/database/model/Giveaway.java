// ===== FILE: src/main/java/com/omnibot/database/model/Giveaway.java =====
package com.omnibot.database.model;

public record Giveaway(
        long id,
        String guildId,
        String channelId,
        String messageId,
        String hostId,
        String prize,
        int winners,
        long endAt,
        String requirementsJson,
        boolean ended
) {}