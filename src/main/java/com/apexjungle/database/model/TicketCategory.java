package com.apexjungle.database.model;

public record TicketCategory(
        String guildId,
        String key,
        String label,
        String emoji,
        String discordCategoryId,
        String transcriptChannelId,
        boolean active,
        int displayOrder
) {}
