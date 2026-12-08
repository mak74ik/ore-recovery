package com.mak74ik.orerecovery.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * /orerecovery (alias /ore) — operator commands (permission 2) for cheating and testing.
 *
 *  info                     ore in this chunk: now / original, per ore
 *  night [count] [radius]   run the midnight rule now, count times, on chunks around you
 *  fullmoon [radius]        run the full-moon rule now
 *  strip [group] [percent]  remove ore from this chunk (simulates players mining it out); group "all" = every ore
 *  rebaseline               current ore of this chunk becomes the new 100%
 *  last                     where ore was placed recently (click to teleport; use spectator mode)
 *  profiles                 what the mod learned: ore -> rock and heights
 *  stats                    tracked chunks, queue, calendar
 *  reload                   re-read config/ore_recovery.json
 */
public final class OreRecoveryCommands {
    private OreRecoveryCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = dispatcher.register(build("orerecovery"));
        dispatcher.register(Commands.literal("ore").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).redirect(root));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("info").executes(OreRecoveryCommands::info))
                .then(Commands.literal("night")
                        .executes(c -> night(c, 1, 0))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 1000))
                                .executes(c -> night(c, IntegerArgumentType.getInteger(c, "count"), 0))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(0, 8))
                                        .executes(c -> night(c, IntegerArgumentType.getInteger(c, "count"), IntegerArgumentType.getInteger(c, "radius"))))))
                .then(Commands.literal("fullmoon")
                        .executes(c -> fullMoon(c, 0))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 8))
                                .executes(c -> fullMoon(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("strip")
                        .executes(c -> strip(c, "all", 100))
                        .then(Commands.argument("group", StringArgumentType.word())
                                .executes(c -> strip(c, StringArgumentType.getString(c, "group"), 100))
                                .then(Commands.argument("percent", IntegerArgumentType.integer(1, 100))
                                        .executes(c -> strip(c, StringArgumentType.getString(c, "group"), IntegerArgumentType.getInteger(c, "percent"))))))
                .then(Commands.literal("rebaseline").executes(OreRecoveryCommands::rebaseline))
                .then(Commands.literal("last").executes(OreRecoveryCommands::last))
                .then(Commands.literal("profiles").executes(OreRecoveryCommands::profiles))
                .then(Commands.literal("stats").executes(OreRecoveryCommands::stats))
                .then(Commands.literal("reload").executes(OreRecoveryCommands::reload));
    }

    // ---------- commands ----------

    private static int info(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        LevelChunk chunk = here(c);
        RecoveryData data = RecoveryData.get(level);
        long night = RecoveryEngine.currentNight(level);
        ChunkOreData d = RecoveryEngine.refresh(level, chunk, data, night);
        ChunkPos cp = chunk.getPos();
        if (d == null) {
            say(c, Component.literal("Chunk " + cp.x() + ", " + cp.z() + ": no ore here.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        say(c, Component.literal("Chunk " + cp.x() + ", " + cp.z() + " — ore now / original: "
                + d.currentTotal() + " / " + d.baselineTotal() + " (" + pct(d.currentTotal(), d.baselineTotal()) + ")")
                .withStyle(ChatFormatting.GOLD));
        int radius = OreRecoveryConfig.get().settings().neighbourRadius();
        for (var e : new TreeMap<>(d.baseline).entrySet()) {
            String g = e.getKey();
            int cur = d.cur(g), base = e.getValue();
            MutableComponent line = Component.literal("  " + g + ": " + cur + " / " + base + " (" + pct(cur, base) + ")");
            if (cur == 0) {
                boolean near = RecoveryEngine.neighbourHas(data, cp, radius, g);
                line.append(Component.literal(near ? "  gone, neighbours have it: not restored"
                        : "  gone everywhere near: returns on full moon").withStyle(near ? ChatFormatting.GRAY : ChatFormatting.AQUA));
            }
            say(c, line.withStyle(cur >= base ? ChatFormatting.GREEN : ChatFormatting.WHITE));
        }
        long moonIn = RecoveryMath.nightsUntilFullMoon(night);
        say(c, Component.literal("Midnight #" + night + (RecoveryMath.isFullMoonNight(night) ? " (full moon)" : "")
                + ", next full moon in " + moonIn + " night(s). This chunk last updated at midnight #" + d.lastNight + ".")
                .withStyle(ChatFormatting.GRAY));
        return d.currentTotal();
    }

    private static int night(CommandContext<CommandSourceStack> c, int count, int radius) {
        return runAround(c, radius, count, false);
    }

    private static int fullMoon(CommandContext<CommandSourceStack> c, int radius) {
        return runAround(c, radius, 1, true);
    }

    private static int runAround(CommandContext<CommandSourceStack> c, int radius, int count, boolean moon) {
        ServerLevel level = c.getSource().getLevel();
        RecoveryData data = RecoveryData.get(level);
        long night = RecoveryEngine.currentNight(level);
        ChunkPos center = here(c).getPos();
        Random rnd = new Random(level.getRandom().nextLong());
        List<BlockPos> placed = new ArrayList<>();
        int chunks = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(center.x() + dx, center.z() + dz);
                if (chunk == null) continue;
                ChunkOreData d = RecoveryEngine.refresh(level, chunk, data, night);
                if (d == null) continue;
                chunks++;
                for (int i = 0; i < count; i++) {
                    if (moon) RecoveryEngine.runFullMoon(level, chunk, data, d, rnd, placed);
                    else RecoveryEngine.runNight(level, chunk, data, d, rnd, placed);
                }
            }
        }
        RecoveryEngine.remember(level, placed);
        String what = moon ? "Full moon" : (count == 1 ? "1 midnight" : count + " midnights");
        int n = placed.size();
        say(c, Component.literal(what + " on " + chunks + " chunk(s): " + n + " ore block(s) placed. ")
                .withStyle(n > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
                .append(clickable("[show]", "/orerecovery last", "List where they are")));
        return n;
    }

    private static int strip(CommandContext<CommandSourceStack> c, String groupArg, int percent) {
        String group = "all".equals(groupArg) ? null : groupArg;
        ServerLevel level = c.getSource().getLevel();
        LevelChunk chunk = here(c);
        RecoveryData data = RecoveryData.get(level);
        RecoveryEngine.refresh(level, chunk, data, RecoveryEngine.currentNight(level)); // baseline before removing
        int removed = RecoveryEngine.strip(level, chunk, data, group, percent, new Random(level.getRandom().nextLong()));
        RecoveryEngine.refresh(level, chunk, data, RecoveryEngine.currentNight(level));
        say(c, Component.literal("Removed " + removed + " ore block(s)" + (group == null ? "" : " of " + group) + (percent < 100 ? " (" + percent + "%)" : "") + " from this chunk.")
                .withStyle(ChatFormatting.YELLOW));
        return removed;
    }

    private static int rebaseline(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        LevelChunk chunk = here(c);
        RecoveryData data = RecoveryData.get(level);
        ChunkOreData d = RecoveryEngine.refresh(level, chunk, data, RecoveryEngine.currentNight(level));
        if (d == null) {
            say(c, Component.literal("No ore in this chunk.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        d.baseline.clear();
        d.baseline.putAll(d.current);
        data.setDirty();
        say(c, Component.literal("Current ore (" + d.currentTotal() + ") is now this chunk's 100%.").withStyle(ChatFormatting.GREEN));
        return d.currentTotal();
    }

    private static int last(CommandContext<CommandSourceStack> c) {
        List<BlockPos> recent = RecoveryEngine.recent(c.getSource().getLevel());
        if (recent.isEmpty()) {
            say(c, Component.literal("Nothing placed yet.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        int from = Math.max(0, recent.size() - 20);
        say(c, Component.literal("Last " + (recent.size() - from) + " of " + recent.size()
                + " placed ore blocks (they are inside rock: use spectator mode, then click):").withStyle(ChatFormatting.GOLD));
        ServerLevel level = c.getSource().getLevel();
        for (int i = recent.size() - 1; i >= from; i--) {
            BlockPos p = recent.get(i);
            String block = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath();
            String pos = p.getX() + " " + p.getY() + " " + p.getZ();
            say(c, Component.literal("  ").append(clickable(pos, "/tp @s " + pos, "Teleport"))
                    .append(Component.literal("  " + block).withStyle(ChatFormatting.GRAY)));
        }
        return recent.size();
    }

    private static int profiles(CommandContext<CommandSourceStack> c) {
        RecoveryData data = RecoveryData.get(c.getSource().getLevel());
        if (data.profiles.isEmpty()) {
            say(c, Component.literal("Nothing learned in this dimension yet (explore new chunks).").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        Map<String, OreProfile> sorted = new TreeMap<>();
        data.profiles.forEach((b, p) -> sorted.put(BuiltInRegistries.BLOCK.getKey(b).toString(), p));
        say(c, Component.literal("Learned ores (" + sorted.size() + "): group, heights, rock").withStyle(ChatFormatting.GOLD));
        sorted.forEach((id, p) -> {
            List<String> hosts = new ArrayList<>();
            p.hosts.keySet().stream().filter(p::acceptsHost)
                    .sorted((a, b) -> p.hosts.get(b) - p.hosts.get(a))
                    .forEach(h -> hosts.add(BuiltInRegistries.BLOCK.getKey(h).getPath()));
            String group = OreClassifier.group(BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(id)).defaultBlockState());
            say(c, Component.literal("  " + id + " [" + (group == null ? "excluded" : group) + "] y " + p.minY + ".." + p.maxY
                    + ", seen " + p.samples + ", in: " + String.join(", ", hosts)));
        });
        return sorted.size();
    }

    private static int stats(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        RecoveryData data = RecoveryData.get(level);
        long night = RecoveryEngine.currentNight(level);
        say(c, Component.literal("Ore Recovery in " + level.dimension().identifier()
                + (RecoveryEngine.enabledIn(level) ? "" : " (DISABLED in config)")).withStyle(ChatFormatting.GOLD));
        say(c, Component.literal("  tracked chunks: " + data.chunks.size() + ", loaded: " + RecoveryEngine.loadedCount(level)
                + ", waiting for scan: " + RecoveryEngine.queueSize(level) + ", learned ores: " + data.profiles.size()));
        say(c, Component.literal("  midnight #" + night + ", next full moon in " + RecoveryMath.nightsUntilFullMoon(night) + " night(s)"));
        Settings s = OreRecoveryConfig.get().settings();
        say(c, Component.literal("  nightly " + (s.nightlyEnabled() ? s.nightlyPercent() + "%" : "off")
                + ", full moon " + (s.fullMoonEnabled() ? s.fullMoonPercent() + "%" : "off")
                + ", vein " + s.minVein() + ".." + s.maxVein() + ", neighbour radius " + s.neighbourRadius()).withStyle(ChatFormatting.GRAY));
        return data.chunks.size();
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        String error = OreRecoveryConfig.reload();
        if (error == null) say(c, Component.literal("Config reloaded.").withStyle(ChatFormatting.GREEN));
        else c.getSource().sendFailure(Component.literal("Config has an error, defaults used: " + error));
        return error == null ? 1 : 0;
    }

    // ---------- helpers ----------

    private static LevelChunk here(CommandContext<CommandSourceStack> c) {
        BlockPos pos = BlockPos.containing(c.getSource().getPosition());
        return c.getSource().getLevel().getChunkAt(pos);
    }

    private static void say(CommandContext<CommandSourceStack> c, Component msg) {
        c.getSource().sendSuccess(() -> msg, false);
    }

    private static String pct(int part, int whole) {
        if (whole <= 0) return "-";
        return Math.round(part * 100.0 / whole) + "%";
    }

    private static MutableComponent clickable(String text, String command, String hover) {
        return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }
}
