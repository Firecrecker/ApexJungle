package com.apexjungle.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DurationParserTest {

    @ParameterizedTest
    @CsvSource({"30s,30", "10m,600", "2h,7200", "7d,604800", "7g,604800", "1w,604800",
            "1d12h,129600", "'1g 12h 30m',131400", "' 10M ',600", "28d,2419200"})
    void parsesDurationsInSeconds(String input, long seconds) {
        assertEquals(Duration.ofSeconds(seconds), DurationParser.parse(input).orElseThrow());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "10", "m", "0m", "-5m", "10x", "10m foo", "1.5h",
            "28d1s", "999999999w", "99999999999999999999s"})
    void rejectsInvalidOrOutOfRangeDurations(String input) {
        assertTrue(DurationParser.parse(input).isEmpty());
    }

    @Test
    void formatsDurationsInItalian() {
        assertEquals("1g 12h 30m", DurationParser.format(131400));
        assertEquals("28g", DurationParser.format(2419200));
        assertEquals("45s", DurationParser.format(45));
    }
}
