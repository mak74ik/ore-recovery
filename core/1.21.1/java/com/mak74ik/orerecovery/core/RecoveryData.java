package com.mak74ik.orerecovery.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;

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
    // Vanilla requires a DataFixTypes (it does not null-check it; NeoForge does). COMMAND_STORAGE has no
    // fixers that touch our keys, and at the current data version the update is a no-op.
    private static final Factory<RecoveryData> FACTORY =
            new Factory<>(RecoveryData::new, RecoveryData::load, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public final Long2ObjectOpenHashMap<ChunkOreData> chunks = new Long2ObjectOpenHashMap<>();
    public final Map<Block, OreProfile> profiles = new HashMap<>();
    /** The last midnight the mod reacted to in this dimension; Long.MIN_VALUE = never. */
    public long lastNight = Long.MIN_VALUE;

    public static RecoveryData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public OreProfile profile(Block ore) {
        return profiles.computeIfAbsent(ore, b -> new OreProfile());
    }

    // ---------- saving ----------
    // chunks: { p: chunk pos (long), n: last night, d: [groupIndex, baseline, current, ...] }, group names in a palette

    @Override
    public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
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
            c.putIntArray("d", packed);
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

    private static RecoveryData load(CompoundTag root, HolderLookup.Provider registries) {
        RecoveryData data = new RecoveryData();
        data.lastNight = root.contains("night") ? root.getLong("night") : Long.MIN_VALUE;
        ListTag paletteTag = root.getList("groups", Tag.TAG_STRING);
        String[] palette = new String[paletteTag.size()];
        for (int i = 0; i < palette.length; i++) palette[i] = paletteTag.getString(i);
        ListTag chunkList = root.getList("chunks", Tag.TAG_COMPOUND);
        for (int i = 0; i < chunkList.size(); i++) {
            CompoundTag c = chunkList.getCompound(i);
            ChunkOreData d = new ChunkOreData();
            d.lastNight = c.getLong("n");
            int[] packed = c.getIntArray("d");
            for (int j = 0; j + 2 < packed.length; j += 3) {
                if (packed[j] < 0 || packed[j] >= palette.length) continue;
                String g = palette[packed[j]];
                d.baseline.put(g, packed[j + 1]);
                d.current.put(g, packed[j + 2]);
            }
            data.chunks.put(c.getLong("p"), d);
        }
        ListTag profileList = root.getList("profiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < profileList.size(); i++) {
            CompoundTag c = profileList.getCompound(i);
            Block ore = block(c.getString("b"));
            if (ore == null) continue; // ore from a removed mod
            OreProfile p = data.profile(ore);
            p.minY = c.getInt("lo");
            p.maxY = c.getInt("hi");
            p.samples = c.getInt("s");
            ListTag hosts = c.getList("h", Tag.TAG_COMPOUND);
            for (int j = 0; j < hosts.size(); j++) {
                CompoundTag ht = hosts.getCompound(j);
                Block host = block(ht.getString("b"));
                if (host != null) p.hosts.merge(host, ht.getInt("c"), Integer::sum);
            }
        }
        return data;
    }

    private static Block block(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        Block b = BuiltInRegistries.BLOCK.get(rl);
        return b == Blocks.AIR ? null : b;
    }
}
