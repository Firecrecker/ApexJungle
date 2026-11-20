// ===== FILE: src/main/java/com/discordbotv2/database/model/Reminder.java =====
package com.discordbotv2.database.model;

public record Reminder(
        long id,
        String userId,
        String guildId,
        String channelId,
        String message,
        long remindAt,
        boolean done
) {}