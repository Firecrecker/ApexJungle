package com.apexjungle.services;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/**
 * Messaggi recenti, solo in memoria: Discord non comunica il contenuto di un messaggio eliminato
 * né quello precedente a una modifica.
 */
public class MessageCache {

    /** Un messaggio pesa 1 ogni 400 caratteri: limita sia il numero sia la memoria (circa 4 milioni di caratteri). */
    private static final int MAX_WEIGHT = 10_000;
    private static final int CHARS_PER_WEIGHT = 400;

    private final Cache<String, CachedMessage> messages = Caffeine.newBuilder()
            .maximumWeight(MAX_WEIGHT)
            .weigher((String id, CachedMessage message) -> 1 + message.length() / CHARS_PER_WEIGHT)
            .expireAfterWrite(Duration.ofHours(24))
            .build();

    /** Messaggi eliminati dal bot con /purge, già registrati nei log di moderazione. */
    private final Cache<String, Boolean> suppressedDeletions = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofMinutes(10))
            .build();

    /**
     * @param fingerprint riconosce una modifica reale anche quando il contenuto non viene conservato
     * @param content     null se la configurazione non consente di conservarlo
     */
    public record CachedMessage(
            String guildId,
            String authorId,
            boolean bot,
            int fingerprint,
            String content,
            List<String> attachments
    ) {
        int length() {
            int length = content == null ? 0 : content.length();
            for (String attachment : attachments) length += attachment.length();
            return length;
        }
    }

    public void put(String messageId, CachedMessage message) { messages.put(messageId, message); }
    public CachedMessage get(String messageId) { return messages.getIfPresent(messageId); }
    public CachedMessage remove(String messageId) { return messages.asMap().remove(messageId); }

    public void forgetGuild(String guildId) {
        messages.asMap().values().removeIf(message -> message.guildId().equals(guildId));
    }

    public void suppressDeletions(Collection<String> messageIds) {
        messageIds.forEach(id -> suppressedDeletions.put(id, true));
    }

    public void restoreDeletions(Collection<String> messageIds) {
        suppressedDeletions.invalidateAll(messageIds);
    }

    public boolean isDeletionSuppressed(String messageId) {
        return suppressedDeletions.getIfPresent(messageId) != null;
    }

    long size() {
        messages.cleanUp();
        return messages.estimatedSize();
    }
}
