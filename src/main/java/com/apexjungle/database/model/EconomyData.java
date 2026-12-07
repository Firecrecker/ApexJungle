// ===== FILE: src/main/java/com/apexjungle/database/model/EconomyData.java =====
package com.apexjungle.database.model;

public record EconomyData(
        String guildId,
        String userId,
        long balance,
        long bank,
        long lastDaily,
        long lastWork,
        String inventoryJson
) {}