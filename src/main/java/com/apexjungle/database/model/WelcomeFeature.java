package com.apexjungle.database.model;

/** Funzioni attivabili separatamente, con le relative colonne della tabella guilds. */
public enum WelcomeFeature {
    WELCOME("Benvenuto", "welcome_channel", "welcome_enabled"),
    GOODBYE("Uscita", "goodbye_channel", "goodbye_enabled"),
    AUTOROLE("Autorole", "autorole_id", "autorole_enabled");

    public final String label;
    /** Colonna con il canale o il ruolo da usare. */
    public final String targetColumn;
    public final String enabledColumn;

    WelcomeFeature(String label, String targetColumn, String enabledColumn) {
        this.label = label;
        this.targetColumn = targetColumn;
        this.enabledColumn = enabledColumn;
    }
}
