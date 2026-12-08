package com.mak74ik.orerecovery.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RecoveryRulesTest {

    private static ChunkOreData chunk(Object... groupBaseCur) {
        ChunkOreData d = new ChunkOreData();
        for (int i = 0; i < groupBaseCur.length; i += 3) {
            d.baseline.put((String) groupBaseCur[i], (Integer) groupBaseCur[i + 1]);
            d.current.put((String) groupBaseCur[i], (Integer) groupBaseCur[i + 2]);
        }
        return d;
    }

    private static int total(List<RecoveryPlanner.Order> orders, String group) {
        return orders.stream().filter(o -> group == null || o.group().equals(group)).mapToInt(RecoveryPlanner.Order::amount).sum();
    }

    // ---------- time ----------

    @Test
    void midnightCounting() {
        assertEquals(-1, RecoveryMath.nightIndex(0));          // morning of day 0
        assertEquals(-1, RecoveryMath.nightIndex(17999));
        assertEquals(0, RecoveryMath.nightIndex(18000));       // first midnight
        assertEquals(0, RecoveryMath.nightIndex(41999));
        assertEquals(1, RecoveryMath.nightIndex(42000));
        assertEquals(1, RecoveryMath.nightIndex(24000 + 23999 + 1));
    }

    @Test
    void sleepingThroughTheNightStillCountsTheMidnight() {
        // sleeping jumps 13000 -> 24000: midnight 18000 is skipped over but the index still advances
        assertEquals(-1, RecoveryMath.nightIndex(13000));
        assertEquals(0, RecoveryMath.nightIndex(24000));
    }

    @Test
    void fullMoons() {
        assertTrue(RecoveryMath.isFullMoonNight(0));
        assertTrue(RecoveryMath.isFullMoonNight(8));
        assertFalse(RecoveryMath.isFullMoonNight(7));
        assertEquals(1, RecoveryMath.fullMoonsBetween(7, 8));
        assertEquals(0, RecoveryMath.fullMoonsBetween(8, 15));
        assertEquals(2, RecoveryMath.fullMoonsBetween(0, 16));
        assertEquals(0, RecoveryMath.fullMoonsBetween(5, 5));
        assertEquals(8, RecoveryMath.nightsUntilFullMoon(8));
        assertEquals(1, RecoveryMath.nightsUntilFullMoon(15));
    }

    @Test
    void amountIsOnePercentButAtLeastAVein() {
        assertEquals(3, RecoveryMath.restoreAmount(300, 1.0, 2));
        assertEquals(2, RecoveryMath.restoreAmount(50, 1.0, 2));  // 0.5 -> at least minVein
        assertEquals(0, RecoveryMath.restoreAmount(0, 1.0, 2));
        assertEquals(0, RecoveryMath.restoreAmount(300, 0, 2));
    }

    // ---------- midnight rule ----------

    @Test
    void fullChunkGetsNothing() {
        var d = chunk("iron", 100, 100, "coal", 200, 200);
        assertTrue(RecoveryPlanner.planNight(d, Settings.defaults(), new Random(1)).isEmpty());
    }

    @Test
    void minedChunkGetsAboutOnePercentOfItsOriginalOre() {
        // owner's example: iron mined down, chunk at ~90%
        var d = chunk("iron", 100, 50, "coal", 400, 400);
        var orders = RecoveryPlanner.planNight(d, Settings.defaults(), new Random(1));
        assertEquals(5, total(orders, null));        // 1% of 500
        assertEquals(5, total(orders, "iron"));      // only iron is missing
    }

    @Test
    void neverGoesAboveOriginal() {
        var d = chunk("iron", 100, 99, "coal", 400, 400);
        var orders = RecoveryPlanner.planNight(d, Settings.defaults(), new Random(1));
        assertEquals(1, total(orders, "iron"));
    }

    @Test
    void veinsAreSplitToMaxSize() {
        var d = chunk("iron", 3000, 10);
        var orders = RecoveryPlanner.planNight(d, Settings.defaults(), new Random(1));
        assertEquals(30, total(orders, null));
        assertTrue(orders.stream().allMatch(o -> o.amount() <= 8));
    }

    @Test
    void goneOreIsNotRestoredAtMidnight() {
        var d = chunk("iron", 100, 50, "coal", 100, 0);
        var orders = RecoveryPlanner.planNight(d, Settings.defaults(), new Random(1));
        assertEquals(0, total(orders, "coal"));
        assertTrue(total(orders, "iron") > 0);
    }

    @Test
    void restoreFollowsWhatIsMissing() {
        var d = chunk("iron", 1000, 500, "gold", 1000, 990);
        int iron = 0, gold = 0;
        Random r = new Random(42);
        for (int i = 0; i < 200; i++) {
            var orders = RecoveryPlanner.planNight(d, Settings.defaults(), r);
            iron += total(orders, "iron");
            gold += total(orders, "gold");
        }
        assertTrue(iron > gold * 10, "iron " + iron + " gold " + gold);
    }

    // ---------- full-moon rule ----------

    @Test
    void goneOreWithNeighboursHavingItIsLeftAlone() {
        var d = chunk("coal", 300, 0, "iron", 100, 100);
        assertTrue(RecoveryPlanner.planFullMoon(d, Settings.defaults(), g -> true, new Random(1)).isEmpty());
    }

    @Test
    void goneOreNowhereNearComesBackOnFullMoon() {
        var d = chunk("coal", 300, 0, "iron", 100, 100);
        var orders = RecoveryPlanner.planFullMoon(d, Settings.defaults(), g -> false, new Random(1));
        assertEquals(4, total(orders, "coal"));      // 1% of 400 (whole chunk)
        assertEquals(0, total(orders, "iron"));      // iron is not gone
    }

    @Test
    void fullMoonOnlyForOreThatIsCompletelyGone() {
        var d = chunk("coal", 300, 1);
        assertTrue(RecoveryPlanner.planFullMoon(d, Settings.defaults(), g -> false, new Random(1)).isEmpty());
    }

    // ---------- grouping by name (ores without per-ore tags) ----------

    @Test
    void oreNamesGroupVariantsTogether() {
        assertEquals("iron", OreNames.groupFromBlockId("minecraft:iron_ore"));
        assertEquals("iron", OreNames.groupFromBlockId("minecraft:deepslate_iron_ore"));
        assertEquals("gold", OreNames.groupFromBlockId("minecraft:nether_gold_ore"));
        assertEquals("quartz", OreNames.groupFromBlockId("minecraft:nether_quartz_ore"));
        assertEquals("tin", OreNames.groupFromBlockId("mymod:tin_ore"));
        assertEquals("lapis", OreNames.groupFromBlockId("minecraft:deepslate_lapis_ore"));
        assertNull(OreNames.groupFromBlockId("minecraft:ancient_debris"));
        assertNull(OreNames.groupFromBlockId("minecraft:stone"));
    }
}
