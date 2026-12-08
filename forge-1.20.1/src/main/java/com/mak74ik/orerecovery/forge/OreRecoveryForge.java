package com.mak74ik.orerecovery.forge;

import com.mak74ik.orerecovery.core.OreClassifier;
import com.mak74ik.orerecovery.core.OreRecoveryCommands;
import com.mak74ik.orerecovery.core.OreRecoveryConfig;
import com.mak74ik.orerecovery.core.RecoveryEngine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge glue: only forwards events into the loader-independent core. */
@Mod(OreRecoveryForge.MOD_ID)
public final class OreRecoveryForge {
    public static final String MOD_ID = "ore_recovery";

    public OreRecoveryForge() {
        OreRecoveryConfig.init(FMLPaths.CONFIGDIR.get());
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk) {
                RecoveryEngine.onChunkLoad(level, chunk.getPos());
            }
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) RecoveryEngine.onChunkUnload(level, e.getChunk().getPos());
        });
        bus.addListener((TickEvent.LevelTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && e.level instanceof ServerLevel level) RecoveryEngine.tick(level);
        });
        bus.addListener((RegisterCommandsEvent e) -> OreRecoveryCommands.register(e.getDispatcher()));
        bus.addListener((TagsUpdatedEvent e) -> OreClassifier.clearCache());
        bus.addListener((ServerStoppedEvent e) -> RecoveryEngine.onServerStopped());
    }
}
