// ===== FILE: src/main/java/com/discordbotv2/database/model/Ticket.java =====
package com.discordbotv2.database.model;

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