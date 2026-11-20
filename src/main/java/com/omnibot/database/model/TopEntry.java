// ===== FILE: src/main/java/com/omnibot/database/model/TopEntry.java =====
package com.omnibot.database.model;

/**
 * Voce generica per classifiche (livelli, economia, ecc.).
 */
public record TopEntry(
        String userId,
        long value
) {}