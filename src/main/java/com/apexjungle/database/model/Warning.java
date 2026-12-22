// ===== FILE: src/main/java/com/apexjungle/database/model/Warning.java =====
package com.apexjungle.database.model;

public record Warning(
        long id,
        String guildId,
        String userId,
        String moderatorId,
        String reason,
        long createdAt,
        boolean active,
        Long caseId
) {}