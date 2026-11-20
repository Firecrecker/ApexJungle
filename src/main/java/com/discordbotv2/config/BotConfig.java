package com.discordbotv2.config;

public record BotConfig(
        String token,
        String ownerId,
        String prefix,
        String databasePath,
        String openaiApiKey,
        String openaiModel,
        String openaiImageModel,
        String perspectiveApiKey,
        String logLevel,
        String timezone,
        // ---- Ticket ----
        String staffRoleId,
        String ticketLogChannel,
        String ticketCategorySupport,
        String ticketCategoryReport,
        String ticketCategoryMinecraft,
        String ticketCategoryOther,
        String transcriptChannelSupport,
        String transcriptChannelReport,
        String transcriptChannelMinecraft,
        String transcriptChannelOther,
        String musicDirectory
) {
    public static final String BOT_VERSION = "1.8.0";
}