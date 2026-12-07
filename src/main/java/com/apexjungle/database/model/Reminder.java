// ===== FILE: src/main/java/com/apexjungle/database/model/Reminder.java =====
package com.apexjungle.database.model;

public record Reminder(
        long id,
        String userId,
        String guildId,
        String channelId,
        String message,
        long remindAt,
        boolean done
) {}