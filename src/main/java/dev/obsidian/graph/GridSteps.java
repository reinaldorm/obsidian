package dev.obsidian.graph;

/** Picks "nice" grid spacings (1, 2 or 5 times a power of ten) for graph axes. */
public final class GridSteps {

    private GridSteps() {
    }

    /** A step of 1, 2 or 5 x 10^n giving about {@code targetLines} lines over {@code range}. */
    public static double nice(double range, int targetLines) {
        if (!(range > 0) || !Double.isFinite(range) || targetLines < 1) {
            return 1;
        }
        double raw = range / targetLines;
        double magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
        double normalized = raw / magnitude;
        double step;
        if (normalized < 1.5) {
            step = 1;
        } else if (normalized < 3.5) {
            step = 2;
        } else if (normalized < 7.5) {
            step = 5;
        } else {
            step = 10;
        }
        return step * magnitude;
    }

    /** Tick spacing for the time ruler: whole ticks only, at least one tick, in seconds-friendly steps when large. */
    public static int ticks(double rangeTicks, int targetLines) {
        int[] friendly = {1, 2, 5, 10, 20, 40, 100, 200, 400, 600, 1200, 2400, 6000, 12000, 24000, 72000};
        double raw = rangeTicks / Math.max(1, targetLines);
        for (int step : friendly) {
            if (step >= raw) {
                return step;
            }
        }
        return friendly[friendly.length - 1];
    }

    /** Decimals needed to tell lines {@code step} apart (0 for steps of 1 or more). */
    public static int decimals(double step) {
        if (!(step > 0) || step >= 1) {
            return 0;
        }
        return (int) Math.min(6, Math.ceil(-Math.log10(step) - 1e-9));
    }

    /** Ruler label for a tick (20 ticks per second): "4s", "1.5s", "1:05". */
    public static String timeLabel(int tick) {
        int sign = tick < 0 ? -1 : 1;
        int abs = Math.abs(tick);
        String prefix = sign < 0 ? "-" : "";
        if (abs >= 1200) {
            int seconds = abs / 20;
            return prefix + (seconds / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
        }
        if (abs % 20 == 0) {
            return prefix + (abs / 20) + "s";
        }
        String text = String.format(java.util.Locale.ROOT, "%.2f", abs / 20.0);
        text = text.replaceAll("0+$", "").replaceAll("\\.$", "");
        return prefix + text + "s";
    }
}
