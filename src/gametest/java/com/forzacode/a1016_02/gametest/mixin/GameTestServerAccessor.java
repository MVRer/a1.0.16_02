package com.forzacode.a1016_02.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;

/** Test runs only: reads the test server's tracker, so the shutdown save can tell whether the run passed. */
@Mixin(GameTestServer.class)
public interface GameTestServerAccessor {
	@Accessor("testTracker")
	MultipleTestTracker a1016_02$testTracker();
}
