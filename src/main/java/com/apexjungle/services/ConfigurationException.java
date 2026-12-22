package com.apexjungle.services;

/** Configurazione rifiutata; il messaggio può essere mostrato all'amministratore. */
public class ConfigurationException extends Exception {
    public ConfigurationException(String message) { super(message); }
}
