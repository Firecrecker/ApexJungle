// ===== FILE: src/main/java/com/omnibot/database/model/Reminder.java =====
package com.omnibot.database.model;

public record Reminder(
        long id,
        String userId,
        String guildId,
        String channelId,
        String message,
        long remindAt,
        boolean done
) {}