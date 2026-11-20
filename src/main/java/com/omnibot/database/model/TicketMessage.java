// ===== FILE: src/main/java/com/omnibot/database/model/TicketMessage.java =====
package com.omnibot.database.model;

public record TicketMessage(
        long id,
        long ticketId,
        String userId,
        String content,
        long sentAt
) {}