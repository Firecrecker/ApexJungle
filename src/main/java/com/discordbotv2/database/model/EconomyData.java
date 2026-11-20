// ===== FILE: src/main/java/com/discordbotv2/database/model/EconomyData.java =====
package com.discordbotv2.database.model;

public record EconomyData(
        String guildId,
        String userId,
        long balance,
        long bank,
        long lastDaily,
        long lastWork,
        String inventoryJson
) {}