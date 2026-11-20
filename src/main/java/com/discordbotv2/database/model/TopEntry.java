// ===== FILE: src/main/java/com/discordbotv2/database/model/TopEntry.java =====
package com.discordbotv2.database.model;

/**
 * Voce generica per classifiche (livelli, economia, ecc.).
 */
public record TopEntry(
        String userId,
        long value
) {}