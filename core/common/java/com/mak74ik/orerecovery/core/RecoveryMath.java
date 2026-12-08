package com.mak74ik.orerecovery.core;

/** Time and amount rules. No Minecraft classes. */
public final class RecoveryMath {
    public static final long DAY = 24000L;
    /** Day time of midnight inside a day (6:00 is 0, so 0:00 is 18000). */
    public static final long MIDNIGHT = 18000L;

    private RecoveryMath() {}

    /**
     * Number of the latest midnight that has already happened at this world time.
     * Night n has its midnight at n * 24000 + 18000; before the first midnight the result is -1.
     */
    public static long nightIndex(long dayTime) {
        return Math.floorDiv(dayTime - MIDNIGHT, DAY);
    }

    /** Midnight number n falls on day n; moon phase 0 (full moon) is every 8th day. */
    public static boolean isFullMoonNight(long night) {
        return Math.floorMod(night, 8) == 0;
    }

    /** Full-moon midnights in (fromExclusive, toInclusive]. */
    public static long fullMoonsBetween(long fromExclusive, long toInclusive) {
        if (toInclusive <= fromExclusive) return 0;
        return Math.floorDiv(toInclusive, 8) - Math.floorDiv(fromExclusive, 8);
    }

    /** Midnights from the given one until the next full-moon midnight (1..8). */
    public static long nightsUntilFullMoon(long lastNight) {
        long next = Math.floorDiv(lastNight, 8) * 8 + 8;
        return next - lastNight;
    }

    /** Blocks to restore: percent of the chunk's baseline, but at least one small vein. */
    public static int restoreAmount(int baselineTotal, double percent, int minVein) {
        if (baselineTotal <= 0 || percent <= 0) return 0;
        return Math.max(minVein, (int) Math.round(baselineTotal * percent / 100.0));
    }
}
