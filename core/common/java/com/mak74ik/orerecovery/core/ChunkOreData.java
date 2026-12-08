package com.mak74ik.orerecovery.core;

import java.util.HashMap;
import java.util.Map;

/**
 * What the mod remembers about one chunk. Plain Java on purpose (no Minecraft classes),
 * so the planning rules can be unit-tested and moved between loaders unchanged.
 * Ore amounts are counted per ore group ("iron", "coal", or a block id for ores without a c:ores/* tag).
 */
public final class ChunkOreData {
    /** Ore count when the mod first saw the chunk: this is "100%". */
    public final Map<String, Integer> baseline = new HashMap<>();
    /** Ore count at the last scan. */
    public final Map<String, Integer> current = new HashMap<>();
    /** The last midnight that was applied to this chunk. */
    public long lastNight;

    public int baselineTotal() {
        int sum = 0;
        for (int v : baseline.values()) sum += v;
        return sum;
    }

    public int currentTotal() {
        int sum = 0;
        for (int v : current.values()) sum += v;
        return sum;
    }

    public int base(String group) {
        return baseline.getOrDefault(group, 0);
    }

    public int cur(String group) {
        return current.getOrDefault(group, 0);
    }

    /** How many blocks of this group are missing compared with the baseline (never negative). */
    public int deficit(String group) {
        return Math.max(0, base(group) - cur(group));
    }

    public void addCurrent(String group, int amount) {
        if (amount != 0) current.merge(group, amount, Integer::sum);
    }
}
