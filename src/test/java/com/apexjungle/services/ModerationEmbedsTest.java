package com.apexjungle.services;

import com.apexjungle.database.model.CaseStatus;
import com.apexjungle.database.model.ModerationAction;
import com.apexjungle.database.model.ModerationCase;
import com.apexjungle.database.model.Warning;
import net.dv8tion.jda.api.entities.MessageEmbed;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationEmbedsTest {

    private static final String LONG_REASON = "*".repeat(500);

    private static ModerationCase moderationCase(ModerationAction action, String reason, CaseStatus status,
                                                 Boolean warningActive, Long clearedBy) {
        return new ModerationCase(123456789L, "100", "123456789012345678", "223456789012345678", action,
                reason, 600L, "323456789012345678", 5, status, 1_700_000_000L, 1_700_000_000L,
                warningActive, clearedBy);
    }

    private static String text(MessageEmbed embed) {
        return embed.getTitle() + "\n" + embed.getDescription() + "\n" + embed.getFields().stream()
                .map(field -> field.getName() + ": " + field.getValue()).collect(Collectors.joining("\n"));
    }

    @ParameterizedTest
    @EnumSource(ModerationAction.class)
    void everyCaseEmbedHasFooterTimestampAndColorForItsKind(ModerationAction action) {
        MessageEmbed embed = ModerationEmbeds.caseEmbed(
                moderationCase(action, LONG_REASON, CaseStatus.COMPLETED, null, null)).build();

        assertEquals("ApexJungle • Moderazione", embed.getFooter().getText());
        assertNotNull(embed.getTimestamp());
        assertEquals(1_700_000_000L, embed.getTimestamp().toEpochSecond());
        assertTrue(text(embed).contains("#123456789"));
        assertEquals(switch (action) {
            case WARN -> ModerationEmbeds.ORANGE;
            case TIMEOUT, KICK, BAN -> ModerationEmbeds.RED;
            case UNBAN, CLEARWARNS -> ModerationEmbeds.GREEN;
            case PURGE -> ModerationEmbeds.BLUE;
        }, embed.getColor());
    }

    @Test
    void caseEmbedStatesOutcomeAndRevocation() {
        assertTrue(text(ModerationEmbeds.caseEmbed(moderationCase(ModerationAction.BAN, null,
                CaseStatus.PENDING, null, null)).build()).contains("Esito non confermato"));
        assertTrue(text(ModerationEmbeds.caseEmbed(moderationCase(ModerationAction.BAN, null,
                CaseStatus.FAILED, null, null)).build()).contains("Fallito"));
        assertTrue(text(ModerationEmbeds.caseEmbed(moderationCase(ModerationAction.WARN, null,
                CaseStatus.COMPLETED, false, 77L)).build()).contains("Revocato dal case #77"));
        assertTrue(text(ModerationEmbeds.caseEmbed(moderationCase(ModerationAction.WARN, null,
                CaseStatus.COMPLETED, true, null)).build()).contains("Nessun motivo specificato"));
    }

    @Test
    void listsWithMaximumLengthReasonsStayWithinDiscordLimits() {
        var warning = new Warning(999_999_999L, "100", "123456789012345678", "223456789012345678",
                LONG_REASON, 1_700_000_000L, true, null);
        MessageEmbed warnings = ModerationEmbeds.warningsEmbed("123456789012345678",
                Collections.nCopies(200, warning)).build();
        assertTrue(text(warnings).contains("200"));
        assertTrue(text(warnings).contains("senza case"));
        assertTrue(text(warnings).contains("altri"));

        MessageEmbed history = ModerationEmbeds.historyEmbed("123456789012345678",
                Collections.nCopies(ModerationEmbeds.LIST_LIMIT, moderationCase(ModerationAction.WARN,
                        LONG_REASON, CaseStatus.COMPLETED, false, 123456789L)), 200).build();
        assertTrue(text(history).contains("200"));
    }

    @Test
    void emptyListsAreExplicit() {
        assertTrue(text(ModerationEmbeds.warningsEmbed("1", Collections.emptyList()).build())
                .contains("Nessun warning attivo"));
        assertTrue(text(ModerationEmbeds.historyEmbed("1", Collections.emptyList(), 0).build())
                .contains("Nessun case"));
        assertFalse(text(ModerationEmbeds.historyEmbed("1", Collections.emptyList(), 0).build())
                .contains("altri"));
    }
}
