package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.forzacode.a1016_02.gametest.GameTestRelease;

import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.MinecraftServer;

/**
 * Test runs only: at the start of each batch (the previous one is done, no test is running) releases what finished
 * tests left behind; see GameTestRelease.
 */
@Mixin(GameTestRunner.class)
abstract class GameTestReleaseMixin {
	@Shadow
	@Final
	private MinecraftServer server;

	@Inject(method = "runBatch", at = @At("HEAD"))
	private void a1016_02$releaseFinished(int index, CallbackInfo ci) {
		GameTestRelease.betweenBatches(this.server, ((GameTestRunner) (Object) this).getTestInfos());
	}
}
