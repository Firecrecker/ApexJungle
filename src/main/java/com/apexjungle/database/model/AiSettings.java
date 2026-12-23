package com.apexjungle.database.model;

/**
 * @param channelId null se l'IA può rispondere in tutti i canali
 * @param usedToday risposte già date oggi (giorno UTC)
 */
public record AiSettings(boolean enabled, String channelId, int dailyLimit, int usedToday) {}
