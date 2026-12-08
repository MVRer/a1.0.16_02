package com.forzacode.a1016_02.gametest;

import com.forzacode.a1016_02.gametest.mixin.GameTestServerAccessor;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.server.MinecraftServer;

/** Test runs only: whether the game test server's shutdown may skip writing the world (see the mixins that call it). */
public final class GameTestFinalSave {
	/** Set once the server starts stopping after a pass; read by the region file writer thread. */
	public static volatile boolean stoppingAfterPass;

	private GameTestFinalSave() {
	}

	/** True only on a GameTestServer whose tests all finished with no required failure. */
	public static boolean skip(MinecraftServer server) {
		if (server instanceof GameTestServer gts) {
			MultipleTestTracker tracker = ((GameTestServerAccessor) gts).a1016_02$testTracker();
			return tracker != null && tracker.isDone() && !tracker.hasFailedRequired();
		}
		return false;
	}
}
