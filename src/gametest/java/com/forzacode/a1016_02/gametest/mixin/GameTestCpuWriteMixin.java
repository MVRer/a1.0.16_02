package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.forzacode.a1016_02.core.GameTestCpuLedger;

import net.minecraft.gametest.framework.GameTestServer;

/** Test runs only: writes core.GameTestCpuLedger's csv when the test server exits (before vanilla's System.exit). */
@Mixin(GameTestServer.class)
abstract class GameTestCpuWriteMixin {
	@Inject(method = "onServerExit", at = @At("HEAD"))
	private void a1016_02$writeCpu(CallbackInfo ci) {
		GameTestCpuLedger.write();
	}
}
