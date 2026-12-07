// ===== FILE: src/main/java/com/apexjungle/database/model/TopEntry.java =====
package com.apexjungle.database.model;

/**
 * Voce generica per classifiche (livelli, economia, ecc.).
 */
public record TopEntry(
        String userId,
        long value
) {}