package com.discordbotv2.config;

public record LavalinkConfig(String uri, String password) {

    public boolean isConfigured() {
        return !uri.isBlank() && !password.isBlank();
    }

    public boolean isPartiallyConfigured() {
        return uri.isBlank() != password.isBlank();
    }
}
