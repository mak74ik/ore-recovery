package com.mak74ik.orerecovery.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/ore_recovery.json. Own JSON file instead of a loader config API so it is the same on every loader.
 * Missing keys keep their defaults; the file is rewritten with all keys after loading.
 */
public final class OreRecoveryConfig {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // --- the file's fields (names are the JSON keys) ---
    public boolean nightlyEnabled = true;
    /** Percent of the chunk's original ore restored every midnight. */
    public double nightlyPercent = 1.0;
    public boolean fullMoonEnabled = true;
    /** Percent restored on a full moon for an ore that is gone from the chunk and from its neighbours. */
    public double fullMoonPercent = 1.0;
    public int minVeinSize = 2;
    public int maxVeinSize = 8;
    /** How far (in chunks) to look for a gone ore before restoring it on a full moon. */
    public int neighbourRadius = 1;
    /** A chunk that was unloaded for a long time catches up at most this many midnights at once. */
    public int maxCatchUpNights = 16;
    /** Chunk scans per tick per dimension (performance). */
    public int chunksPerTick = 8;
    /** Block ids ("minecraft:ancient_debris") or ore groups ("diamond") that are never restored. */
    public List<String> excluded = new ArrayList<>();
    /** Dimension ids where the mod does nothing ("minecraft:the_end"). */
    public List<String> disabledDimensions = new ArrayList<>();

    private static volatile OreRecoveryConfig instance = new OreRecoveryConfig();
    private static Path file;

    public static OreRecoveryConfig get() {
        return instance;
    }

    public static void init(Path configDir) {
        file = configDir.resolve("ore_recovery.json");
        reload();
    }

    /** @return null on success, otherwise the error text */
    public static String reload() {
        String error = null;
        OreRecoveryConfig loaded = new OreRecoveryConfig();
        if (file != null && Files.exists(file)) {
            try {
                OreRecoveryConfig read = GSON.fromJson(Files.readString(file), OreRecoveryConfig.class);
                if (read != null) loaded = read;
            } catch (Exception e) {
                error = e.getMessage();
                LOG.error("[Ore Recovery] could not read {}, using defaults: {}", file, error);
            }
        }
        if (loaded.excluded == null) loaded.excluded = new ArrayList<>();
        if (loaded.disabledDimensions == null) loaded.disabledDimensions = new ArrayList<>();
        instance = loaded;
        if (error == null && file != null) {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(loaded));
            } catch (IOException e) {
                LOG.warn("[Ore Recovery] could not write {}: {}", file, e.getMessage());
            }
        }
        OreClassifier.clearCache();
        return error;
    }

    public Settings settings() {
        int min = Math.max(1, minVeinSize);
        return new Settings(nightlyEnabled, nightlyPercent, fullMoonEnabled, fullMoonPercent,
                min, Math.max(min, maxVeinSize), Math.max(0, neighbourRadius),
                Math.max(1, maxCatchUpNights), Math.max(1, chunksPerTick));
    }
}
