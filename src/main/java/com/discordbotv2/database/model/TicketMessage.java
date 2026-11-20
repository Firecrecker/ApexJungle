// ===== FILE: src/main/java/com/discordbotv2/database/model/TicketMessage.java =====
package com.discordbotv2.database.model;

public record TicketMessage(
        long id,
        long ticketId,
        String userId,
        String content,
        long sentAt
) {}