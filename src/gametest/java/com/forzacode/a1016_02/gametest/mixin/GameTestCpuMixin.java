package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.forzacode.a1016_02.core.GameTestCpuLedger;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;

/**
 * Test runs only (the game test mod, never the mod's jar): the server thread's CPU time each game test costs, for
 * core.GameTestCpuLedger. Its ticks (the test method's start, timed callbacks, sequences, assertions, finish listeners)
 * and the placing of its structure count for it.
 */
@Mixin(GameTestInfo.class)
abstract class GameTestCpuMixin {
	@WrapMethod(method = "tick")
	private void a1016_02$cpuTick(GameTestRunner runner, Operation<Void> original) {
		boolean on = GameTestCpuLedger.enter(((GameTestInfo) (Object) this).id().toString(), false);
		try {
			original.call(runner);
		} finally {
			if (on) {
				GameTestCpuLedger.exit(true);
			}
		}
	}

	@WrapMethod(method = "prepareTestStructure")
	private GameTestInfo a1016_02$cpuPrepare(Operation<GameTestInfo> original) {
		boolean on = GameTestCpuLedger.enter(((GameTestInfo) (Object) this).id().toString(), true);
		try {
			return original.call();
		} finally {
			if (on) {
				GameTestCpuLedger.exit(false);
			}
		}
	}

	@WrapMethod(method = "placeStructure")
	private void a1016_02$cpuPlace(Operation<Void> original) {
		boolean on = GameTestCpuLedger.enter(((GameTestInfo) (Object) this).id().toString(), true);
		try {
			original.call();
		} finally {
			if (on) {
				GameTestCpuLedger.exit(false);
			}
		}
	}
}
