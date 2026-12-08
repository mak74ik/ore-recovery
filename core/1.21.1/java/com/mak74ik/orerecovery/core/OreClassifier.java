package com.mak74ik.orerecovery.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which blocks are ore, and which ore group they belong to.
 * An ore is anything in the common tag c:ores (vanilla and modded ores are tagged there by convention).
 * The group comes from its c:ores/&lt;name&gt; tag, so iron_ore and deepslate_iron_ore are both "iron";
 * an ore without such a tag is its own group (its block id).
 */
public final class OreClassifier {
    public static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));
    private static final String NOT_ORE = "";
    private static final Map<Block, String> CACHE = new ConcurrentHashMap<>();

    private OreClassifier() {}

    /** Call when tags or the config change. */
    public static void clearCache() {
        CACHE.clear();
    }

    /** The ore group of this block, or null if it is not a restorable ore. */
    public static String group(BlockState state) {
        Block block = state.getBlock();
        String g = CACHE.get(block);
        if (g == null) {
            g = compute(state);
            CACHE.put(block, g);
        }
        return g.isEmpty() ? null : g;
    }

    public static boolean isOre(BlockState state) {
        return group(state) != null;
    }

    @SuppressWarnings("deprecation")
    private static String compute(BlockState state) {
        if (!state.is(ORES)) return NOT_ORE;
        Block block = state.getBlock();
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        var excluded = OreRecoveryConfig.get().excluded;
        if (excluded.contains(id)) return NOT_ORE;
        String group = block.builtInRegistryHolder().tags()
                .map(TagKey::location)
                .filter(loc -> loc.getNamespace().equals("c") && loc.getPath().startsWith("ores/"))
                .map(loc -> loc.getPath().substring("ores/".length()))
                .filter(name -> !name.isEmpty() && !name.contains("/"))
                .sorted()
                .findFirst()
                .orElseGet(() -> {
                    String byName = OreNames.groupFromBlockId(id); // no per-ore tag: group by block name
                    return byName != null ? byName : id;
                });
        if (excluded.contains(group)) return NOT_ORE;
        return group;
    }
}
