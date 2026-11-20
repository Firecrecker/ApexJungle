// ===== FILE: src/main/java/com/omnibot/database/model/EconomyData.java =====
package com.omnibot.database.model;

public record EconomyData(
        String guildId,
        String userId,
        long balance,
        long bank,
        long lastDaily,
        long lastWork,
        String inventoryJson
) {}