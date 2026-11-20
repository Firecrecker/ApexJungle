// ===== FILE: src/main/java/com/omnibot/database/model/Warning.java =====
package com.omnibot.database.model;

public record Warning(
        long id,
        String guildId,
        String userId,
        String moderatorId,
        String reason,
        long createdAt,
        boolean active
) {}