// ===== FILE: src/main/java/com/apexjungle/database/model/TicketMessage.java =====
package com.apexjungle.database.model;

public record TicketMessage(
        long id,
        long ticketId,
        String userId,
        String content,
        long sentAt
) {}