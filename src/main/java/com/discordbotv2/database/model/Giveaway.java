// ===== FILE: src/main/java/com/discordbotv2/database/model/Giveaway.java =====
package com.discordbotv2.database.model;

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