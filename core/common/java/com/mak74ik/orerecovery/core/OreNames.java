package com.mak74ik.orerecovery.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fallback ore grouping by block name, for ores without a per-ore tag. No Minecraft classes. */
public final class OreNames {
    // optional rock prefix, the ore name, then _ore (also "..._ore_block"-free plain names)
    private static final Pattern ORE = Pattern.compile("^(?:deepslate_|nether_|end_|stone_|netherrack_|endstone_|blackstone_|basalt_|tuff_|granite_|diorite_|andesite_)?([a-z0-9_]+?)_ore$");

    private OreNames() {}

    /**
     * "minecraft:deepslate_iron_ore" -> "iron", "nether_gold_ore" -> "gold", "mymod:tin_ore" -> "tin".
     * @return the ore name, or null if the block path does not look like "&lt;something&gt;_ore"
     */
    public static String groupFromBlockId(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        Matcher m = ORE.matcher(path);
        return m.matches() ? m.group(1) : null;
    }
}
