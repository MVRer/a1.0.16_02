package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.forzacode.a1016_02.gametest.GameTestFinalSave;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;

/**
 * Test runs only (the game test mod, never the mod's jar): after a passing run the game test server's shutdown flushes
 * the chunk writes still queued in the IO workers; those region file writes are dropped (only chunk, POI and entity
 * region files go through RegionFileStorage). The flag is set by GameTestSkipFinalSaveMixin only on a GameTestServer
 * that passed, so a failed run writes everything as vanilla does.
 */
@Mixin(RegionFileStorage.class)
abstract class GameTestSkipRegionWritesMixin {
	@Inject(method = "write", at = @At("HEAD"), cancellable = true)
	private void a1016_02$dropWriteWhenPassed(ChunkPos pos, CompoundTag tag, CallbackInfo ci) {
		if (GameTestFinalSave.stoppingAfterPass) {
			ci.cancel();
		}
	}
}
