package com.apexjungle.services;

import com.apexjungle.services.MessageCache.CachedMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageCacheTest {

    private static CachedMessage message(String guildId, String content) {
        return new CachedMessage(guildId, "3", false, 0, content, List.of());
    }

    @Test
    void bothTheNumberOfMessagesAndTheirTotalSizeAreBounded() {
        MessageCache shortMessages = new MessageCache();
        for (int i = 0; i < 10_500; i++) shortMessages.put("" + i, message("100", "ciao"));
        assertTrue(shortMessages.size() <= 10_000, "" + shortMessages.size());
        assertTrue(shortMessages.size() > 9_000, "" + shortMessages.size());

        MessageCache longMessages = new MessageCache();
        for (int i = 0; i < 2_000; i++) longMessages.put("" + i, message("100", "x".repeat(4_000)));
        assertTrue(longMessages.size() <= 1_000, "" + longMessages.size());
    }

    @Test
    void forgettingAGuildKeepsTheOthers() {
        MessageCache cache = new MessageCache();
        cache.put("1", message("100", "a"));
        cache.put("2", message("200", "b"));
        cache.forgetGuild("100");
        assertNull(cache.get("1"));
        assertNotNull(cache.get("2"));
        assertEquals("b", cache.remove("2").content());
        assertNull(cache.get("2"));
    }
}
