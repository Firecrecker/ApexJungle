package com.omnibot.panels;

public record PanelOption(
        String roleId,
        String label,
        String emoji,
        int displayOrder
) {
}
