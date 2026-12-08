package com.mak74ik.orerecovery.fabric;

import com.mak74ik.orerecovery.core.OreClassifier;
import com.mak74ik.orerecovery.core.OreRecoveryCommands;
import com.mak74ik.orerecovery.core.OreRecoveryConfig;
import com.mak74ik.orerecovery.core.RecoveryEngine;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric glue: only forwards events into the loader-independent core. */
public final class OreRecoveryFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        OreRecoveryConfig.init(FabricLoader.getInstance().getConfigDir());
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> RecoveryEngine.onChunkLoad(level, chunk.getPos()));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> RecoveryEngine.onChunkUnload(level, chunk.getPos()));
        ServerTickEvents.END_LEVEL_TICK.register(RecoveryEngine::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> OreRecoveryCommands.register(dispatcher));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> OreClassifier.clearCache());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RecoveryEngine.onServerStopped());
    }
}
