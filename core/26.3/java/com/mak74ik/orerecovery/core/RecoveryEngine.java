package com.mak74ik.orerecovery.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.random.RandomGenerator;

/**
 * Does the work in the world: scans chunks, keeps baselines, and grows veins at midnight.
 * Uses only vanilla classes; the loader glue just forwards chunk load/unload, level tick and server stop.
 *
 * Chunks are not touched while unloaded: each chunk remembers the last midnight it got,
 * and when it is loaded again it catches up on the midnights it missed.
 */
public final class RecoveryEngine {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Direction[] DIRS = Direction.values();
    private static final int RECENT_LIMIT = 200;
    private static final Map<ResourceKey<Level>, LevelState> STATES = new ConcurrentHashMap<>();

    private RecoveryEngine() {}

    static final class LevelState {
        final Queue<Long> queue = new ConcurrentLinkedQueue<>();
        final Set<Long> queued = ConcurrentHashMap.newKeySet();
        final Set<Long> loaded = ConcurrentHashMap.newKeySet();
        /** Recently placed ore, newest last; shown by /orerecovery last. */
        final List<BlockPos> recent = new ArrayList<>();
        int placedThisNight;
        boolean reportPending;
    }

    private static LevelState state(ServerLevel level) {
        return STATES.computeIfAbsent(level.dimension(), k -> new LevelState());
    }

    // ---------- hooks called by the loader glue ----------

    public static void onChunkLoad(ServerLevel level, ChunkPos pos) {
        LevelState st = state(level);
        long key = pos.pack();
        st.loaded.add(key);
        enqueue(st, key);
    }

    public static void onChunkUnload(ServerLevel level, ChunkPos pos) {
        state(level).loaded.remove(pos.pack());
    }

    public static void onServerStopped() {
        STATES.clear();
    }

    public static void tick(ServerLevel level) {
        if (!enabledIn(level)) return;
        LevelState st = state(level);
        RecoveryData data = RecoveryData.get(level);
        long night = currentNight(level);
        if (data.lastNight == Long.MIN_VALUE) {
            data.lastNight = night;
            data.setDirty();
        } else if (night != data.lastNight) {
            // a midnight passed (or time was set back): every loaded chunk gets checked
            LOG.info("[Ore Recovery] {}: midnight #{}{}, checking {} loaded chunks",
                    level.dimension().identifier(), night, RecoveryMath.isFullMoonNight(night) ? " (full moon)" : "", st.loaded.size());
            data.lastNight = night;
            data.setDirty();
            for (long key : st.loaded) enqueue(st, key);
            st.placedThisNight = 0;
            st.reportPending = true;
        }
        int budget = OreRecoveryConfig.get().settings().chunksPerTick();
        while (budget-- > 0) {
            Long key = st.queue.poll();
            if (key == null) break;
            st.queued.remove(key);
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk != null) st.placedThisNight += processChunk(level, chunk, data, night);
        }
        if (st.reportPending && st.queue.isEmpty()) {
            st.reportPending = false;
            LOG.info("[Ore Recovery] {}: midnight #{} done, {} ore blocks restored", level.dimension().identifier(), night, st.placedThisNight);
        }
    }

    // ---------- public helpers (also used by commands) ----------

    public static boolean enabledIn(ServerLevel level) {
        return !OreRecoveryConfig.get().disabledDimensions.contains(level.dimension().identifier().toString());
    }

    /** Midnights are counted with the overworld clock, so every dimension shares one calendar. */
    public static long currentNight(ServerLevel level) {
        return RecoveryMath.nightIndex(level.getServer().overworld().getOverworldClockTime());
    }

    public static int queueSize(ServerLevel level) {
        return state(level).queue.size();
    }

    public static int loadedCount(ServerLevel level) {
        return state(level).loaded.size();
    }

    public static List<BlockPos> recent(ServerLevel level) {
        return state(level).recent;
    }

    /**
     * Rescans the chunk. On first sight its ore becomes the baseline (and teaches the ore profiles).
     * @return the chunk's data, or null if the chunk has no ore at all
     */
    public static ChunkOreData refresh(ServerLevel level, LevelChunk chunk, RecoveryData data, long night) {
        long key = chunk.getPos().pack();
        ChunkOreData d = data.chunks.get(key);
        if (d == null) {
            Map<String, Integer> counts = scan(level, chunk, data);
            if (counts.isEmpty()) return null;
            d = new ChunkOreData();
            d.baseline.putAll(counts);
            d.current.putAll(counts);
            d.lastNight = night;
            data.chunks.put(key, d);
            data.setDirty();
            return d;
        }
        Map<String, Integer> counts = scan(level, chunk, null);
        if (!counts.equals(d.current)) {
            d.current.clear();
            d.current.putAll(counts);
            data.setDirty();
        }
        return d;
    }

    /** Runs the midnight rule once on this chunk. @return blocks placed */
    public static int runNight(ServerLevel level, LevelChunk chunk, RecoveryData data, ChunkOreData d, RandomGenerator rnd, List<BlockPos> placed) {
        var orders = RecoveryPlanner.planNight(d, OreRecoveryConfig.get().settings(), rnd);
        return apply(level, chunk, data, d, orders, rnd, placed);
    }

    /** Runs the full-moon rule once on this chunk. @return blocks placed */
    public static int runFullMoon(ServerLevel level, LevelChunk chunk, RecoveryData data, ChunkOreData d, RandomGenerator rnd, List<BlockPos> placed) {
        Settings s = OreRecoveryConfig.get().settings();
        ChunkPos cp = chunk.getPos();
        var orders = RecoveryPlanner.planFullMoon(d, s, g -> neighbourHas(data, cp, s.neighbourRadius(), g), rnd);
        return apply(level, chunk, data, d, orders, rnd, placed);
    }

    /**
     * Does a nearby chunk still have this ore? A neighbour the mod has never scanned counts as "yes":
     * it is unexplored, so the player can go there.
     */
    public static boolean neighbourHas(RecoveryData data, ChunkPos center, int radius, String group) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx == 0 && dz == 0) continue;
                ChunkOreData n = data.chunks.get(ChunkPos.pack(center.x() + dx, center.z() + dz));
                if (n == null || n.cur(group) > 0) return true;
            }
        }
        return false;
    }

    public static void remember(ServerLevel level, List<BlockPos> placed) {
        List<BlockPos> recent = state(level).recent;
        recent.addAll(placed);
        if (recent.size() > RECENT_LIMIT) recent.subList(0, recent.size() - RECENT_LIMIT).clear();
    }

    // ---------- internals ----------

    private static void enqueue(LevelState st, long key) {
        if (st.queued.add(key)) st.queue.add(key);
    }

    private static int processChunk(ServerLevel level, LevelChunk chunk, RecoveryData data, long night) {
        ChunkOreData d = refresh(level, chunk, data, night);
        if (d == null) return 0;
        if (night <= d.lastNight) {
            if (night < d.lastNight) { // time was set back: just follow it
                d.lastNight = night;
                data.setDirty();
            }
            return 0;
        }
        Settings s = OreRecoveryConfig.get().settings();
        long missed = night - d.lastNight;
        int nights = (int) Math.min(missed, s.maxCatchUpNights());
        int moons = (int) Math.min(RecoveryMath.fullMoonsBetween(d.lastNight, night), s.maxCatchUpNights());
        Random rnd = new Random(level.getRandom().nextLong());
        List<BlockPos> placed = new ArrayList<>();
        if (s.nightlyEnabled()) {
            for (int i = 0; i < nights; i++) runNight(level, chunk, data, d, rnd, placed);
        }
        if (s.fullMoonEnabled()) {
            for (int i = 0; i < moons; i++) runFullMoon(level, chunk, data, d, rnd, placed);
        }
        d.lastNight = night;
        data.setDirty();
        remember(level, placed);
        return placed.size();
    }

    private static int apply(ServerLevel level, LevelChunk chunk, RecoveryData data, ChunkOreData d,
                             List<RecoveryPlanner.Order> orders, RandomGenerator rnd, List<BlockPos> placed) {
        int total = 0;
        for (var o : orders) {
            int n = placeVein(level, chunk, data, o.group(), o.amount(), rnd, placed);
            d.addCurrent(o.group(), n);
            total += n;
        }
        if (total > 0) data.setDirty();
        return total;
    }

    /** Counts ore per group. With learnInto != null it also records heights and host rock of each ore. */
    static Map<String, Integer> scan(ServerLevel level, LevelChunk chunk, RecoveryData learnInto) {
        Map<String, Integer> counts = new HashMap<>();
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos np = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir() || !section.maybeHas(OreClassifier::isOre)) continue;
            int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState s = section.getBlockState(x, y, z);
                        String g = OreClassifier.group(s);
                        if (g == null) continue;
                        counts.merge(g, 1, Integer::sum);
                        if (learnInto == null) continue;
                        OreProfile p = learnInto.profile(s.getBlock());
                        p.observeOre(baseY + y);
                        for (Direction dir : DIRS) {
                            int nx = x + dir.getStepX(), nz = z + dir.getStepZ();
                            if (nx < 0 || nx > 15 || nz < 0 || nz > 15) continue;
                            np.set(baseX + nx, baseY + y + dir.getStepY(), baseZ + nz);
                            BlockState n = chunk.getBlockState(np);
                            if (isRock(chunk, np, n)) p.observeHost(n.getBlock());
                        }
                    }
                }
            }
        }
        if (learnInto != null && !counts.isEmpty()) learnInto.setDirty();
        return counts;
    }

    /** A full, solid, non-ore block without fluid: something ore can sit in. */
    private static boolean isRock(net.minecraft.world.level.BlockGetter getter, BlockPos pos, BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && !OreClassifier.isOre(s) && s.isSolidRender();
    }

    /** The ore blocks of a group the mod has learned in this dimension. */
    private static List<Block> variants(RecoveryData data, String group) {
        List<Block> out = new ArrayList<>();
        for (var e : data.profiles.entrySet()) {
            if (e.getValue().samples > 0 && group.equals(OreClassifier.group(e.getKey().defaultBlockState()))) out.add(e.getKey());
        }
        out.sort((a, b) -> Integer.compare(data.profiles.get(b).samples, data.profiles.get(a).samples));
        return out;
    }

    /**
     * Grows one vein of up to `amount` blocks inside the chunk. Ore only replaces rock that this ore
     * naturally sits in, at heights where it naturally occurs, and only if the block is buried:
     * all six sides solid, no air or fluid. So a player never sees ore appear and cannot farm it.
     */
    static int placeVein(ServerLevel level, LevelChunk chunk, RecoveryData data, String group, int amount,
                         RandomGenerator rnd, List<BlockPos> placedOut) {
        List<Block> variants = variants(data, group);
        if (variants.isEmpty() || amount <= 0) return 0;
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        int samplesTotal = 0;
        for (Block b : variants) samplesTotal += data.profiles.get(b).samples;

        for (int attempt = 0; attempt < 48; attempt++) {
            // pick a variant by how common it is, then a height where it occurs
            int roll = rnd.nextInt(samplesTotal);
            Block pick = variants.get(0);
            for (Block b : variants) {
                roll -= data.profiles.get(b).samples;
                if (roll < 0) { pick = b; break; }
            }
            OreProfile p = data.profiles.get(pick);
            int y = p.minY + rnd.nextInt(p.maxY - p.minY + 1);
            BlockPos seed = new BlockPos(baseX + rnd.nextInt(16), y, baseZ + rnd.nextInt(16));
            Block seedOre = chooseOre(level, seed, variants, data);
            if (seedOre == null) continue;

            List<BlockPos> vein = new ArrayList<>();
            Set<BlockPos> seen = new HashSet<>();
            seen.add(seed);
            place(level, seed, seedOre, vein);
            List<BlockPos> frontier = new ArrayList<>(List.of(seed));
            List<Direction> dirs = new ArrayList<>(List.of(DIRS));
            while (vein.size() < amount && !frontier.isEmpty()) {
                int fi = rnd.nextInt(frontier.size());
                BlockPos from = frontier.get(fi);
                shuffle(dirs, rnd);
                boolean grew = false;
                for (Direction dir : dirs) {
                    BlockPos next = from.relative(dir);
                    if (!seen.add(next) || !inChunk(chunk, next)) continue;
                    Block ore = chooseOre(level, next, variants, data);
                    if (ore == null) continue;
                    place(level, next, ore, vein);
                    frontier.add(next);
                    grew = true;
                    break;
                }
                if (!grew) frontier.remove(fi);
            }
            placedOut.addAll(vein);
            return vein.size();
        }
        return 0;
    }

    private static void place(ServerLevel level, BlockPos pos, Block ore, List<BlockPos> vein) {
        level.setBlock(pos, ore.defaultBlockState(), Block.UPDATE_CLIENTS);
        vein.add(pos.immutable());
    }

    /** Which ore of the group fits this spot (by host rock and height), or null if the spot is not allowed. */
    private static Block chooseOre(ServerLevel level, BlockPos pos, List<Block> variants, RecoveryData data) {
        BlockState here = loadedState(level, pos);
        if (here == null || here.isAir() || OreClassifier.isOre(here)) return null;
        Block hostBlock = here.getBlock();
        Block best = null;
        int bestWeight = 0;
        for (Block v : variants) {
            OreProfile p = data.profiles.get(v);
            if (!p.inHeight(pos.getY())) continue;
            int w = p.hostWeight(hostBlock);
            if (w > bestWeight) { best = v; bestWeight = w; }
        }
        if (best == null || !isBuried(level, pos)) return null;
        return best;
    }

    private static boolean isBuried(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction dir : DIRS) {
            n.setWithOffset(pos, dir);
            BlockState s = loadedState(level, n);
            if (s == null || s.isAir() || !s.getFluidState().isEmpty() || !s.isSolidRender()) return false;
        }
        return true;
    }

    /** Block state if its chunk is loaded, else null (never loads or generates chunks). */
    private static BlockState loadedState(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return null;
        LevelChunk c = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return c == null ? null : c.getBlockState(pos);
    }

    private static boolean inChunk(LevelChunk chunk, BlockPos pos) {
        return (pos.getX() >> 4) == chunk.getPos().x() && (pos.getZ() >> 4) == chunk.getPos().z()
                && !chunk.isOutsideBuildHeight(pos);
    }

    private static <T> void shuffle(List<T> list, RandomGenerator rnd) {
        for (int i = list.size() - 1; i > 0; i--) Collections.swap(list, i, rnd.nextInt(i + 1));
    }

    /** Used by /orerecovery strip: what rock to put back where ore was. */
    static Block fillerFor(RecoveryData data, Block ore) {
        OreProfile p = data.profiles.get(ore);
        Block host = p == null ? null : p.mainHost();
        return host != null ? host : net.minecraft.world.level.block.Blocks.STONE;
    }

    /** Removes ore from the chunk (all groups, or one; each block with the given chance). For testing: simulates players mining. */
    public static int strip(ServerLevel level, LevelChunk chunk, RecoveryData data, String onlyGroup, int percent, RandomGenerator rnd) {
        int removed = 0;
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY() + 1; // getMaxY is inclusive
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int y = minY; y < maxY; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    p.set(baseX + x, y, baseZ + z);
                    BlockState s = chunk.getBlockState(p);
                    String g = OreClassifier.group(s);
                    if (g == null || (onlyGroup != null && !onlyGroup.equals(g))) continue;
                    if (percent < 100 && rnd.nextInt(100) >= percent) continue;
                    level.setBlock(p, fillerFor(data, s.getBlock()).defaultBlockState(), Block.UPDATE_CLIENTS);
                    removed++;
                }
            }
        }
        return removed;
    }
}
