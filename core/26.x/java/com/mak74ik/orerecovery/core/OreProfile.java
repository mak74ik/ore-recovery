package com.mak74ik.orerecovery.core;

import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.Map;

/**
 * What the mod learned about one ore block from naturally generated chunks:
 * which rock it sits in (stone, deepslate, netherrack, a modded stone...) and at which heights.
 * Restored ore copies this, so it works for modded ores without a hand-written list.
 */
public final class OreProfile {
    /** A rock counts as host if at least this share of the observed neighbours were that rock. */
    static final double HOST_SHARE = 0.08;

    public final Map<Block, Integer> hosts = new HashMap<>();
    public int minY = Integer.MAX_VALUE;
    public int maxY = Integer.MIN_VALUE;
    public int samples;
    private int hostTotal = -1;

    public void observeOre(int y) {
        samples++;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
    }

    public void observeHost(Block host) {
        hosts.merge(host, 1, Integer::sum);
        hostTotal = -1;
    }

    private int hostTotal() {
        if (hostTotal < 0) {
            int t = 0;
            for (int v : hosts.values()) t += v;
            hostTotal = t;
        }
        return hostTotal;
    }

    public boolean acceptsHost(Block block) {
        Integer c = hosts.get(block);
        return c != null && c >= Math.max(1, hostTotal() * HOST_SHARE);
    }

    public int hostWeight(Block block) {
        return acceptsHost(block) ? hosts.get(block) : 0;
    }

    public boolean inHeight(int y) {
        return samples > 0 && y >= minY && y <= maxY;
    }

    /** The most common host, used to fill the hole when /orerecovery strip removes ore. */
    public Block mainHost() {
        Block best = null;
        int bestCount = -1;
        for (var e : hosts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }
}
