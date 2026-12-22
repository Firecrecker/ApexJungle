// ===== FILE: src/main/java/com/apexjungle/database/model/Giveaway.java =====
package com.apexjungle.database.model;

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
        boolean ended,
        boolean announced
) {}