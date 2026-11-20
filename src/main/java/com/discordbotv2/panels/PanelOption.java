package com.discordbotv2.panels;

public record PanelOption(
        String roleId,
        String label,
        String emoji,
        int displayOrder
) {
}
