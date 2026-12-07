package com.apexjungle.panels;

public record PanelOption(
        String roleId,
        String label,
        String emoji,
        int displayOrder
) {
}
