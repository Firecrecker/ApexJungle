// ===== FILE: src/main/java/com/discordbotv2/database/model/Warning.java =====
package com.discordbotv2.database.model;

public record Warning(
        long id,
        String guildId,
        String userId,
        String moderatorId,
        String reason,
        long createdAt,
        boolean active
) {}