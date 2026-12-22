package com.apexjungle.database.model;

/** Tipi di azione registrati nei case. Il nome della costante è il valore salvato nel database. */
public enum ModerationAction {
    WARN("Warning"),
    CLEARWARNS("Revoca warning"),
    TIMEOUT("Timeout"),
    KICK("Espulsione"),
    BAN("Ban"),
    UNBAN("Revoca ban"),
    PURGE("Eliminazione messaggi");

    public final String label;

    ModerationAction(String label) {
        this.label = label;
    }
}
