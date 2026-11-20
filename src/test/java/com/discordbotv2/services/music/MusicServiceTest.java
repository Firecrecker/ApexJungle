package com.discordbotv2.services.music;

import com.discordbotv2.config.LavalinkConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MusicServiceTest {

    @Test
    void missingLavalinkConfigurationLeavesOtherBotFeaturesAvailable() {
        MusicService music = new MusicService("unused-token", new LavalinkConfig("", ""));

        assertNull(music.client());
        assertTrue(music.availabilityError().contains("LAVALINK_URI"));
    }

    @Test
    void invalidLavalinkUriDisablesMusicWithAnExplicitConfigurationError() {
        MusicService music = new MusicService("unused-token",
                new LavalinkConfig("http://localhost:2333", "unused-password"));

        assertNull(music.client());
        assertTrue(music.availabilityError().contains("ws://"));
    }

    @Test
    void completeLavalinkConfigurationIsNotMarkedAsPartial() {
        LavalinkConfig config = new LavalinkConfig("wss://audio.example:443", "configured");

        assertTrue(config.isConfigured());
        assertFalse(config.isPartiallyConfigured());
    }
}
