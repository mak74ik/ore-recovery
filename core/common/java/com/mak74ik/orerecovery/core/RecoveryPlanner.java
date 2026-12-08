package com.mak74ik.orerecovery.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Decides WHAT to restore in a chunk; the engine then decides WHERE. No Minecraft classes.
 *
 * Rules (agreed with the owner):
 *  - every midnight a mined chunk gets back ~1% of its original ore as small veins,
 *    only for ore groups that are still present in the chunk, never above 100%;
 *  - an ore group that is completely gone is left alone if a neighbouring chunk still has it;
 *    if no neighbour has it, it comes back by ~1% on each full moon.
 */
public final class RecoveryPlanner {
    /** One vein to place: group and number of blocks. */
    public record Order(String group, int amount) {}

    private RecoveryPlanner() {}

    public static List<Order> planNight(ChunkOreData d, Settings s, RandomGenerator rnd) {
        Map<String, Integer> deficits = new TreeMap<>(); // sorted: same seed gives the same plan
        for (var e : d.baseline.entrySet()) {
            String g = e.getKey();
            if (d.cur(g) <= 0) continue; // fully gone: handled by the full-moon rule
            int def = d.deficit(g);
            if (def > 0) deficits.put(g, def);
        }
        int totalDeficit = sum(deficits);
        if (totalDeficit == 0) return List.of();
        int amount = Math.min(totalDeficit, RecoveryMath.restoreAmount(d.baselineTotal(), s.nightlyPercent(), s.minVein()));
        return split(deficits, amount, s, rnd);
    }

    public static List<Order> planFullMoon(ChunkOreData d, Settings s, Predicate<String> neighbourHas, RandomGenerator rnd) {
        List<Order> orders = new ArrayList<>();
        for (String g : new TreeMap<>(d.baseline).keySet()) {
            if (d.base(g) <= 0 || d.cur(g) > 0) continue;
            if (neighbourHas.test(g)) continue;
            int amount = Math.min(d.base(g), RecoveryMath.restoreAmount(d.baselineTotal(), s.fullMoonPercent(), s.minVein()));
            Map<String, Integer> one = new LinkedHashMap<>();
            one.put(g, d.base(g));
            orders.addAll(split(one, amount, s, rnd));
        }
        return orders;
    }

    /** Cuts the amount into veins of at most maxVein, choosing groups in proportion to what they are missing. */
    static List<Order> split(Map<String, Integer> deficits, int amount, Settings s, RandomGenerator rnd) {
        Map<String, Integer> left = new LinkedHashMap<>(deficits);
        List<Order> orders = new ArrayList<>();
        int maxVein = Math.max(1, s.maxVein());
        while (amount > 0 && sum(left) > 0) {
            String g = pickWeighted(left, rnd);
            int size = Math.min(amount, Math.min(maxVein, left.get(g)));
            orders.add(new Order(g, size));
            amount -= size;
            left.merge(g, -size, Integer::sum);
        }
        return orders;
    }

    static String pickWeighted(Map<String, Integer> weights, RandomGenerator rnd) {
        int total = sum(weights);
        int roll = rnd.nextInt(total);
        for (var e : weights.entrySet()) {
            int w = Math.max(0, e.getValue());
            if (roll < w) return e.getKey();
            roll -= w;
        }
        throw new IllegalStateException("empty weights");
    }

    private static int sum(Map<String, Integer> m) {
        int s = 0;
        for (int v : m.values()) s += Math.max(0, v);
        return s;
    }
}
