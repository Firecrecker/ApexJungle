package com.apexjungle.database.model;

/** Eventi registrabili. Il nome della costante è il valore salvato nel database. */
public enum LogEventType {
    MESSAGE_DELETE("Messaggi eliminati", true),
    MESSAGE_EDIT("Messaggi modificati", true),
    MEMBER_JOIN("Ingressi nel server", true),
    MEMBER_LEAVE("Uscite dal server", true),
    BAN("Ban e revoche", true),
    TIMEOUT("Timeout", true),
    NICKNAME("Cambi di nickname", true),
    ROLE("Ruoli aggiunti o rimossi", false),
    VOICE("Canali vocali", false);

    public final String label;
    public final boolean enabledByDefault;

    LogEventType(String label, boolean enabledByDefault) {
        this.label = label;
        this.enabledByDefault = enabledByDefault;
    }
}
