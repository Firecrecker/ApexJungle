package com.discordbotv2.database.model;

public record EmbedData(
        long id,
        String guildId,
        String name,
        String title,
        String description,
        String color,
        String footer,
        String thumbnail,
        String image,
        String authorName,
        String authorIcon,
        boolean timestamp,
        String fieldsJson,
        String buttonsJson,
        String createdBy,
        long createdAt
) {}