package dev.obsidian.replay;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplayFormatTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final Instant NOW = ZonedDateTime.of(2026, 11, 29, 15, 0, 0, 0, UTC).toInstant();

    private static long at(int year, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, UTC).toInstant().toEpochMilli();
    }

    @Test
    void duration() {
        assertEquals("0s", ReplayFormat.duration(0));
        assertEquals("8s", ReplayFormat.duration(160));
        assertEquals("2m 05s", ReplayFormat.duration(125 * 20));
        assertEquals("1h 02m", ReplayFormat.duration((3600 + 125) * 20));
        assertEquals("—", ReplayFormat.duration(-1));
    }

    @Test
    void fileSize() {
        assertEquals("512 B", ReplayFormat.fileSize(512));
        assertEquals("4.0 KB", ReplayFormat.fileSize(4096));
        assertEquals("18 MB", ReplayFormat.fileSize(18L * 1024 * 1024));
        assertEquals("1.5 GB", ReplayFormat.fileSize(1536L * 1024 * 1024));
        assertEquals("—", ReplayFormat.fileSize(-1));
    }

    @Test
    void shortDate() {
        assertEquals("Today 00:03", ReplayFormat.shortDate(at(2026, 11, 29, 0, 3), NOW, UTC));
        assertEquals("Yesterday 18:20", ReplayFormat.shortDate(at(2026, 11, 28, 18, 20), NOW, UTC));
        assertEquals("Nov 12", ReplayFormat.shortDate(at(2026, 11, 12, 9, 0), NOW, UTC));
        assertEquals("Nov 12, 2025", ReplayFormat.shortDate(at(2025, 11, 12, 9, 0), NOW, UTC));
        assertEquals("—", ReplayFormat.shortDate(0, NOW, UTC));
    }

    @Test
    void fullDate() {
        assertEquals("Nov 29, 2026 00:03", ReplayFormat.fullDate(at(2026, 11, 29, 0, 3), UTC));
    }

    @Test
    void replayCount() {
        assertEquals("1 replay", ReplayFormat.replayCount(1));
        assertEquals("4 replays", ReplayFormat.replayCount(4));
    }

    @Test
    void naturalOrder() {
        NaturalOrder n = NaturalOrder.INSTANCE;
        assertEquals(true, n.compare("Clip 2", "Clip 10") < 0);
        assertEquals(true, n.compare("clip 007", "Clip 7") == 0);
        assertEquals(true, n.compare("b", "A") > 0);
        assertEquals(true, n.compare("Clip", "Clip 1") < 0);
    }
}
