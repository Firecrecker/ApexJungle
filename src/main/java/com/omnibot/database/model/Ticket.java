// ===== FILE: src/main/java/com/omnibot/database/model/Ticket.java =====
package com.omnibot.database.model;

public record Ticket(
        long id,
        String guildId,
        String channelId,
        String userId,
        String category,
        String claimedBy,
        String status,
        long createdAt,
        Long closedAt
) {}