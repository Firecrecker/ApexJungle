// ===== FILE: src/main/java/com/omnibot/database/model/LevelData.java =====
package com.omnibot.database.model;

public record LevelData(
        String guildId,
        String userId,
        long xp,
        int level,
        long lastMsgAt
) {}