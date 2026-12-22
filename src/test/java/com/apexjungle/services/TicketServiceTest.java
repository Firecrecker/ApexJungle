package com.apexjungle.services;

import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketServiceTest {

    @Test
    void simultaneousCloseIsRejectedInsteadOfSendingASecondTranscript() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var first = pool.submit(() -> TicketService.closeOnce("simultaneous", () -> {
                started.countDown();
                try {
                    return finish.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException error) {
                    return false;
                }
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertEquals(TicketService.CloseResult.ALREADY_CLOSING,
                    TicketService.closeOnce("simultaneous", () -> {
                        throw new AssertionError("La seconda chiusura non deve essere eseguita");
                    }));
            finish.countDown();
            assertEquals(TicketService.CloseResult.CLOSED, first.get(5, TimeUnit.SECONDS));
            assertEquals(TicketService.CloseResult.ALREADY_CLOSING,
                    TicketService.closeOnce("simultaneous", () -> true));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedCloseCanBeRetried() {
        assertEquals(TicketService.CloseResult.FAILED,
                TicketService.closeOnce("retry", () -> false));
        assertEquals(TicketService.CloseResult.CLOSED,
                TicketService.closeOnce("retry", () -> true));
    }

    @Test
    void escapesMassMentionsAndDiscordMentionTokensWithoutChangingEmailAddresses() {
        assertEquals(
                "@\u200Beveryone @\u200Bhere <\u200B@123> <\u200B@!123> <\u200B@&456> "
                        + "<\u200B#789> user@example.com",
                TicketService.escapeReportMentions(
                        "@everyone @here <@123> <@!123> <@&456> <#789> user@example.com"));
    }

    @Test
    void missingStaffRoleDoesNotAttemptToParseAnEmptyDiscordId() {
        Guild guild = (Guild) Proxy.newProxyInstance(
                Guild.class.getClassLoader(),
                new Class<?>[]{Guild.class},
                (proxy, method, args) -> {
                    throw new AssertionError("Guild methods should not be called for a blank role ID");
                });

        assertNull(TicketService.getRoleIfConfigured(guild, ""));
        assertNull(TicketService.getRoleIfConfigured(guild, "   "));
    }
}
