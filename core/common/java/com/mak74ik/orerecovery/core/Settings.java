package com.mak74ik.orerecovery.core;

/** The numbers the planner needs, taken from the config file. Plain Java so tests can build it. */
public record Settings(
        boolean nightlyEnabled,
        double nightlyPercent,
        boolean fullMoonEnabled,
        double fullMoonPercent,
        int minVein,
        int maxVein,
        int neighbourRadius,
        int maxCatchUpNights,
        int chunksPerTick) {

    public static Settings defaults() {
        return new Settings(true, 1.0, true, 1.0, 2, 8, 1, 16, 8);
    }
}
