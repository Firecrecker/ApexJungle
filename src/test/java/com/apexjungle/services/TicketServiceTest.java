package com.apexjungle.services;

import net.dv8tion.jda.api.entities.Guild;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TicketServiceTest {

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
