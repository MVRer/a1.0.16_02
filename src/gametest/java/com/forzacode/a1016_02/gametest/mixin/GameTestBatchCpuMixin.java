package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.forzacode.a1016_02.core.GameTestCpuLedger;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.gametest.framework.GameTestRunner;

/**
 * Test runs only: starting a batch (environment, structures' grid; vanilla calls it from inside the last test's finish)
 * counts for no test, so it is taken out of the test whose tick it runs in (core.GameTestCpuLedger). The structures it
 * places still count for their own tests.
 */
@Mixin(GameTestRunner.class)
abstract class GameTestBatchCpuMixin {
	@WrapMethod(method = "runBatch")
	private void a1016_02$cpuBatch(int index, Operation<Void> original) {
		boolean on = GameTestCpuLedger.enter(null, false);
		try {
			original.call(index);
		} finally {
			if (on) {
				GameTestCpuLedger.exit(false);
			}
		}
	}
}
