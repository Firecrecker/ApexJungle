// ===== FILE: src/main/java/com/apexjungle/database/model/LevelData.java =====
package com.apexjungle.database.model;

public record LevelData(
        String guildId,
        String userId,
        long xp,
        int level,
        long lastMsgAt
) {}