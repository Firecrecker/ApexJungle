package com.discordbotv2.panels;

import java.util.List;

public record RolePanel(
        String id,
        String guildId,
        String channelId,
        String messageId,
        String type,
        String title,
        String description,
        long createdAt,
        long updatedAt,
        List<PanelOption> options
) {
}
