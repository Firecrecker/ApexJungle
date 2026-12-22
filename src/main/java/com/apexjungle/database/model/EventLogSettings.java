package com.apexjungle.database.model;

import java.util.Set;

/** @param channelId null se il logging è disattivato */
public record EventLogSettings(
        String channelId,
        boolean includeContent,
        Set<LogEventType> enabledTypes
) {
    public boolean logs(LogEventType type) {
        return channelId != null && enabledTypes.contains(type);
    }
}
