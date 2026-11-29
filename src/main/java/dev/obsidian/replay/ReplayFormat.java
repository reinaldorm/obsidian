package dev.obsidian.replay;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Human-friendly text for replay metadata.
 */
public final class ReplayFormat {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter SAME_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm", Locale.ENGLISH);

    private ReplayFormat() {
    }

    /** "8s", "2m 05s", "1h 02m". Unknown/negative durations give "—". */
    public static String duration(int ticks) {
        if (ticks < 0) {
            return "—";
        }
        long totalSeconds = ticks / 20L;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds / 60) % 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%dh %02dm", hours, minutes);
        }
        if (minutes > 0) {
            return String.format(Locale.ROOT, "%dm %02ds", minutes, seconds);
        }
        return seconds + "s";
    }

    /** "512 B", "4.2 KB", "18 MB", "1.3 GB" (1024-based, one decimal under 10). */
    public static String fileSize(long bytes) {
        if (bytes < 0) {
            return "—";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        if (value < 10) {
            return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
        }
        return String.format(Locale.ROOT, "%d %s", Math.round(value), units[unit]);
    }

    /** Short date for list rows: "Today 00:03", "Yesterday 18:20", "Nov 12", "Nov 12, 2025". */
    public static String shortDate(long millis, Instant now, ZoneId zone) {
        if (millis <= 0) {
            return "—";
        }
        ZonedDateTime when = Instant.ofEpochMilli(millis).atZone(zone);
        LocalDate today = now.atZone(zone).toLocalDate();
        LocalDate day = when.toLocalDate();
        if (day.equals(today)) {
            return "Today " + TIME.format(when);
        }
        if (day.equals(today.minusDays(1))) {
            return "Yesterday " + TIME.format(when);
        }
        if (day.getYear() == today.getYear()) {
            return SAME_YEAR.format(when);
        }
        return OTHER_YEAR.format(when);
    }

    /** Full date for the details panel: "Nov 29, 2026 00:03". */
    public static String fullDate(long millis, ZoneId zone) {
        if (millis <= 0) {
            return "—";
        }
        return FULL.format(Instant.ofEpochMilli(millis).atZone(zone));
    }

    /** "1 replay" / "4 replays". */
    public static String replayCount(int count) {
        return count == 1 ? "1 replay" : count + " replays";
    }
}
