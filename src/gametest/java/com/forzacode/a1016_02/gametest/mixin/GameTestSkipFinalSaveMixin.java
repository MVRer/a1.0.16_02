package com.forzacode.a1016_02.gametest.mixin;

import com.forzacode.a1016_02.gametest.GameTestFinalSave;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.MinecraftServer;

/**
 * Test runs only (the game test mod, never the mod's jar): when every required test passed, the game test server skips
 * the world save of its shutdown (stopServer -> saveAllChunks: chunks, level.dat, saved data; see also
 * GameTestSkipChunkWritesMixin for the chunk writes of the unload and close), which is ~0.7 GB of
 * region files that the build moves aside and deletes. When a required test failed, or the tests never started, the save
 * runs as before and the world stays for debugging. Only a GameTestServer is affected (checked on the instance);
 * players are still saved by stopServer's own PlayerList.saveAll, and the survey files are written by the tests, not here.
 */
@Mixin(MinecraftServer.class)
abstract class GameTestSkipFinalSaveMixin {
	@Inject(method = "stopServer", at = @At("HEAD"))
	private void a1016_02$markStopping(CallbackInfo ci) {
		GameTestFinalSave.stoppingAfterPass = GameTestFinalSave.skip((MinecraftServer) (Object) this);
	}

	@Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
	private void a1016_02$skipSaveWhenPassed(boolean silent, boolean flush, boolean force, CallbackInfoReturnable<Boolean> cir) {
		if (GameTestFinalSave.skip((MinecraftServer) (Object) this)) {
			cir.setReturnValue(true);
		}
	}
}
