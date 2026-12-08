package com.mak74ik.orerecovery.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Per-dimension save file (world/&lt;dim&gt;/data/ore_recovery.dat): chunk baselines and learned ore profiles.
 * Vanilla SavedData, so it is the same on every loader.
 */
public final class RecoveryData extends SavedData {
    public static final String NAME = "ore_recovery";
    // 1.21.5+: saved data is codec-based. We keep our compact NBT layout and wrap it in CompoundTag.CODEC.
    // A DataFixTypes is passed because Fabric's vanilla code does not null-check it (no fixers touch our keys).
    private static final SavedDataType<RecoveryData> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(NAME, NAME), RecoveryData::new,
            CompoundTag.CODEC.xmap(RecoveryData::load, d -> d.toTag(new CompoundTag())), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public final Long2ObjectOpenHashMap<ChunkOreData> chunks = new Long2ObjectOpenHashMap<>();
    public final Map<Block, OreProfile> profiles = new HashMap<>();
    /** The last midnight the mod reacted to in this dimension; Long.MIN_VALUE = never. */
    public long lastNight = Long.MIN_VALUE;

    public static RecoveryData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public OreProfile profile(Block ore) {
        return profiles.computeIfAbsent(ore, b -> new OreProfile());
    }

    // ---------- saving ----------
    // chunks: { p: chunk pos (long), n: last night, d: [groupIndex, baseline, current, ...] }, group names in a palette

    public CompoundTag toTag(CompoundTag root) {
        root.putLong("night", lastNight);
        List<String> palette = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        ListTag chunkList = new ListTag();
        for (var e : chunks.long2ObjectEntrySet()) {
            ChunkOreData d = e.getValue();
            List<Integer> packed = new ArrayList<>();
            for (var g : d.baseline.keySet()) {
                int gi = index.computeIfAbsent(g, k -> {
                    palette.add(k);
                    return palette.size() - 1;
                });
                packed.add(gi);
                packed.add(d.base(g));
                packed.add(d.cur(g));
            }
            CompoundTag c = new CompoundTag();
            c.putLong("p", e.getLongKey());
            c.putLong("n", d.lastNight);
            c.putIntArray("d", packed.stream().mapToInt(Integer::intValue).toArray());
            chunkList.add(c);
        }
        ListTag paletteTag = new ListTag();
        for (String g : palette) paletteTag.add(StringTag.valueOf(g));
        root.put("groups", paletteTag);
        root.put("chunks", chunkList);

        ListTag profileList = new ListTag();
        for (var e : profiles.entrySet()) {
            OreProfile p = e.getValue();
            if (p.samples == 0) continue;
            CompoundTag c = new CompoundTag();
            c.putString("b", BuiltInRegistries.BLOCK.getKey(e.getKey()).toString());
            c.putInt("lo", p.minY);
            c.putInt("hi", p.maxY);
            c.putInt("s", p.samples);
            ListTag hosts = new ListTag();
            for (var h : p.hosts.entrySet()) {
                CompoundTag ht = new CompoundTag();
                ht.putString("b", BuiltInRegistries.BLOCK.getKey(h.getKey()).toString());
                ht.putInt("c", h.getValue());
                hosts.add(ht);
            }
            c.put("h", hosts);
            profileList.add(c);
        }
        root.put("profiles", profileList);
        return root;
    }

    private static RecoveryData load(CompoundTag root) {
        RecoveryData data = new RecoveryData();
        data.lastNight = root.getLongOr("night", Long.MIN_VALUE);
        ListTag paletteTag = root.getListOrEmpty("groups");
        String[] palette = new String[paletteTag.size()];
        for (int i = 0; i < palette.length; i++) palette[i] = paletteTag.getStringOr(i, "");
        ListTag chunkList = root.getListOrEmpty("chunks");
        for (int i = 0; i < chunkList.size(); i++) {
            CompoundTag c = chunkList.getCompoundOrEmpty(i);
            ChunkOreData d = new ChunkOreData();
            d.lastNight = c.getLongOr("n", 0L);
            int[] packed = c.getIntArray("d").orElse(new int[0]);
            for (int j = 0; j + 2 < packed.length; j += 3) {
                if (packed[j] < 0 || packed[j] >= palette.length) continue;
                String g = palette[packed[j]];
                d.baseline.put(g, packed[j + 1]);
                d.current.put(g, packed[j + 2]);
            }
            data.chunks.put(c.getLongOr("p", 0L), d);
        }
        ListTag profileList = root.getListOrEmpty("profiles");
        for (int i = 0; i < profileList.size(); i++) {
            CompoundTag c = profileList.getCompoundOrEmpty(i);
            Block ore = block(c.getStringOr("b", ""));
            if (ore == null) continue; // ore from a removed mod
            OreProfile p = data.profile(ore);
            p.minY = c.getIntOr("lo", 0);
            p.maxY = c.getIntOr("hi", 0);
            p.samples = c.getIntOr("s", 0);
            ListTag hosts = c.getListOrEmpty("h");
            for (int j = 0; j < hosts.size(); j++) {
                CompoundTag ht = hosts.getCompoundOrEmpty(j);
                Block host = block(ht.getStringOr("b", ""));
                if (host != null) p.hosts.merge(host, ht.getIntOr("c", 0), Integer::sum);
            }
        }
        return data;
    }

    private static Block block(String id) {
        Identifier rl = Identifier.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        Block b = BuiltInRegistries.BLOCK.getValue(rl);
        return b == Blocks.AIR ? null : b;
    }
}
