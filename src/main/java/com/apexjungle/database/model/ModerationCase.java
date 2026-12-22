package com.apexjungle.database.model;

/**
 * @param userId          null solo per PURGE senza filtro utente
 * @param durationSeconds solo per TIMEOUT
 * @param channelId       solo per PURGE
 * @param affectedCount   messaggi eliminati (PURGE) o warning revocati (CLEARWARNS)
 * @param warningActive   solo per WARN: letto dal warning collegato, non dal case
 * @param clearedByCaseId solo per WARN revocati: case CLEARWARNS che li ha revocati
 */
public record ModerationCase(
        long id,
        String guildId,
        String userId,
        String moderatorId,
        ModerationAction action,
        String reason,
        Long durationSeconds,
        String channelId,
        Integer affectedCount,
        CaseStatus status,
        long createdAt,
        long updatedAt,
        Boolean warningActive,
        Long clearedByCaseId
) {}
