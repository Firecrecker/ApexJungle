package com.apexjungle.services;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Durate nel formato 30s, 10m, 2h, 7d (o 7g), 1w, anche combinate: 1d12h. */
public final class DurationParser {

    /** Limite di Discord per i timeout. */
    public static final Duration MAX = Duration.ofDays(28);

    private static final Pattern FORMAT = Pattern.compile("(?:\\d{1,9}[smhdgw]\\s*)+");
    private static final Pattern PART = Pattern.compile("(\\d{1,9})([smhdgw])");

    private DurationParser() {}

    /** @return la durata, oppure vuoto se il formato non è valido o è fuori dai limiti */
    public static Optional<Duration> parse(String input) {
        if (input == null) return Optional.empty();
        String value = input.trim().toLowerCase(Locale.ROOT);
        if (!FORMAT.matcher(value).matches()) return Optional.empty();

        long seconds = 0;
        Matcher matcher = PART.matcher(value);
        while (matcher.find()) {
            seconds += Long.parseLong(matcher.group(1)) * secondsPerUnit(matcher.group(2).charAt(0));
            if (seconds > MAX.toSeconds()) return Optional.empty();
        }
        return seconds > 0 ? Optional.of(Duration.ofSeconds(seconds)) : Optional.empty();
    }

    public static String format(long totalSeconds) {
        Duration duration = Duration.ofSeconds(totalSeconds);
        StringBuilder out = new StringBuilder();
        append(out, duration.toDaysPart(), "g");
        append(out, duration.toHoursPart(), "h");
        append(out, duration.toMinutesPart(), "m");
        append(out, duration.toSecondsPart(), "s");
        return out.toString().trim();
    }

    private static void append(StringBuilder out, long value, String unit) {
        if (value > 0) out.append(value).append(unit).append(' ');
    }

    private static long secondsPerUnit(char unit) {
        return switch (unit) {
            case 's' -> 1;
            case 'm' -> 60;
            case 'h' -> 3_600;
            case 'd', 'g' -> 86_400;
            case 'w' -> 604_800;
            default -> throw new IllegalArgumentException("Unità non supportata: " + unit);
        };
    }
}
