package com.sereyt.androidnsexporter.core;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Time helpers shared by the exporter core. The code only uses API level 26+
 * java.time classes, which are available on every supported Android version.
 */
public final class TimeUtil {

    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private TimeUtil() {
    }

    /** Local timestamp with numeric zone offset, as LibreView expects. */
    public static String localIso(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    /** UTC timestamp. */
    public static String utcIso(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).toString();
    }

    /** UTC timestamp without fractional seconds, for Nightscout filters. */
    public static String utcQueryIso(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis)
                .truncatedTo(ChronoUnit.SECONDS)
                .toString();
    }

    public static String display(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .format(DISPLAY_FORMAT);
    }

    /**
     * Parses a Nightscout timestamp. Accepts epoch milliseconds (number or
     * numeric string) and ISO-8601 strings with an offset or Z suffix.
     */
    public static Long parseTimestamp(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return null;
            }
            return (long) d;
        }
        String s = String.valueOf(value).trim();
        if (s.isEmpty() || "null".equals(s)) {
            return null;
        }
        try {
            double d = Double.parseDouble(s);
            if (!Double.isNaN(d) && !Double.isInfinite(d)) {
                return (long) d;
            }
        } catch (NumberFormatException ignored) {
            // fall through to ISO parsing
        }
        try {
            return Instant.parse(s).toEpochMilli();
        } catch (DateTimeParseException ignored) {
            // try an explicit offset next
        }
        try {
            return OffsetDateTime.parse(s).toInstant().toEpochMilli();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
