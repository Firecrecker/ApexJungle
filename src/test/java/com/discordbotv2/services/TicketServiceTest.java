package com.discordbotv2.services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TicketServiceTest {

    @Test
    void escapesMassMentionsAndDiscordMentionTokensWithoutChangingEmailAddresses() {
        assertEquals(
                "@\u200Beveryone @\u200Bhere <\u200B@123> <\u200B@!123> <\u200B@&456> "
                        + "<\u200B#789> user@example.com",
                TicketService.escapeReportMentions(
                        "@everyone @here <@123> <@!123> <@&456> <#789> user@example.com"));
    }
}
