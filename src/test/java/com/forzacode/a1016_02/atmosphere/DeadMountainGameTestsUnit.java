package com.forzacode.a1016_02.atmosphere;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link DeadMountainGameTests} (no world needed). */
class DeadMountainGameTestsUnit {
	@Test
	void deadMountainAreaMatchesTheScarCircle() {
		Mc.mod();
		DeadMountains.Area area = new DeadMountains.Area(100, -40, 20);
		// The world's dead mountain column test: dx*dx + dz*dz <= r*r.
		for (int x = 70; x <= 130; x++) {
			for (int z = -70; z <= -10; z++) {
				long dx = x - 100;
				long dz = z + 40;
				assertTrue(area.inCircle(x, z) == (dx * dx + dz * dz <= 400), "edge differs from the scar's at " + x + " " + z);
			}
		}
		assertTrue(Math.abs(area.edgeDistance(130.5, -39.5) - 10.0) < 1.0E-9 && area.edgeDistance(100.5, -39.5) == -20.0, "edge distance");

		// The quiet: eased fade out while inside, a slower return after leaving, no jumps.
		AtmosphereConfig cfg = AtmosphereConfig.get();
		double quiet = 0.0;
		double last = 1.0;
		int ticks = 0;
		while (quiet < 1.0) {
			quiet = Curves.quietStep(quiet, true, cfg.deadMountainFadeOutTicks, cfg.deadMountainRestoreTicks);
			double v = Curves.quietVolume(quiet);
			assertTrue(v <= last && last - v < 0.05, "the quiet drops in a step at tick " + ticks);
			last = v;
			ticks++;
		}
		assertTrue(Math.abs(ticks - Math.max(1, cfg.deadMountainFadeOutTicks)) <= 1 && last == 0.0, "fade out took " + ticks + " ticks");
		ticks = 0;
		while (quiet > 0.0) {
			quiet = Curves.quietStep(quiet, false, cfg.deadMountainFadeOutTicks, cfg.deadMountainRestoreTicks);
			double v = Curves.quietVolume(quiet);
			assertTrue(v >= last && v - last < 0.05, "the sound comes back in a step at tick " + ticks);
			last = v;
			ticks++;
		}
		assertTrue(Math.abs(ticks - Math.max(1, cfg.deadMountainRestoreTicks)) <= 1 && last == 1.0, "restore took " + ticks + " ticks");
		assertTrue(cfg.deadMountainRestoreTicks >= cfg.deadMountainFadeOutTicks, "the sound comes back faster than it goes");
	}
}
