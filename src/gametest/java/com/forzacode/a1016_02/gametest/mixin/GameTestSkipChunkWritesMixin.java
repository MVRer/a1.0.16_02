package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.forzacode.a1016_02.gametest.GameTestFinalSave;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Test runs only (the game test mod, never the mod's jar): on the game test server, once every test is done and none
 * failed, a chunk is not written to its region file (shutdown unloads and flushes every loaded chunk). Anything else, a
 * failed run included, writes as vanilla does.
 */
@Mixin(ChunkMap.class)
abstract class GameTestSkipChunkWritesMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true)
	private void a1016_02$skipChunkWriteWhenPassed(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
		if (GameTestFinalSave.skip(this.level.getServer())) {
			cir.setReturnValue(false);
		}
	}
}
