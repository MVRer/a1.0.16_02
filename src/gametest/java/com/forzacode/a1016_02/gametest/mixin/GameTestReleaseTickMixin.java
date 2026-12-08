package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.forzacode.a1016_02.gametest.GameTestRelease;

import net.minecraft.gametest.framework.GameTestTicker;

/** Test runs only: runs the release a batch start marked, before any test of this tick runs; see GameTestRelease. */
@Mixin(GameTestTicker.class)
abstract class GameTestReleaseTickMixin {
	@Inject(method = "tick", at = @At("HEAD"))
	private void a1016_02$releaseMarked(CallbackInfo ci) {
		GameTestRelease.tickStarting();
	}
}
