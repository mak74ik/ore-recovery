package com.mak74ik.orerecovery.neoforge;

import com.mak74ik.orerecovery.core.OreClassifier;
import com.mak74ik.orerecovery.core.OreRecoveryCommands;
import com.mak74ik.orerecovery.core.OreRecoveryConfig;
import com.mak74ik.orerecovery.core.RecoveryEngine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** NeoForge glue: only forwards events into the loader-independent core. */
@Mod(OreRecoveryNeoForge.MOD_ID)
public final class OreRecoveryNeoForge {
    public static final String MOD_ID = "ore_recovery";

    public OreRecoveryNeoForge(IEventBus modBus) {
        OreRecoveryConfig.init(FMLPaths.CONFIGDIR.get());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk) {
                RecoveryEngine.onChunkLoad(level, chunk.getPos());
            }
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) RecoveryEngine.onChunkUnload(level, e.getChunk().getPos());
        });
        bus.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) RecoveryEngine.tick(level);
        });
        bus.addListener((RegisterCommandsEvent e) -> OreRecoveryCommands.register(e.getDispatcher()));
        bus.addListener((TagsUpdatedEvent e) -> OreClassifier.clearCache());
        bus.addListener((ServerStoppedEvent e) -> RecoveryEngine.onServerStopped());
    }
}
