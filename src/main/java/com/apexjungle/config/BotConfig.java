package com.apexjungle.config;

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
        // ---- Ticket avanzati ----
        boolean ticketArchiveEnabled,
        boolean ticketDmEnabled,
        int ticketInactiveCloseHours,
        String ticketQuestionsSupport,
        String ticketQuestionsReport,
        String ticketQuestionsMinecraft,
        String ticketQuestionsOther,
        // ---- IA ----
        String aiApiKey,
        String aiBaseUrl,
        String aiModel
) {
    public static final String BOT_VERSION = "1.5.3";
}