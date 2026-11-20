// ===== FILE: src/main/java/com/discordbotv2/database/model/LevelData.java =====
package com.discordbotv2.database.model;

public record LevelData(
        String guildId,
        String userId,
        long xp,
        int level,
        long lastMsgAt
) {}