package com.forzacode.a1016_02.atmosphere.card;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import com.forzacode.a1016_02.atmosphere.sc.InStep;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedAtmosphereTests} (no world needed). */
class SelfCreatedAtmosphereTestsUnit {
	/** The pure rules: the look back, the spot behind, the night's key, the fog, the surface. */
	@Test
	void inStepsPureRules() {
		Mc.mod();
		Vec3 behind = new Vec3(0, 0, -1);
		assertTrue(InStep.lookingBack(new Vec3(0, -0.3, -2), behind, 70) && InStep.lookingBack(new Vec3(Math.sin(Math.toRadians(69)), 0, -Math.cos(Math.toRadians(69))), behind, 70)
				&& !InStep.lookingBack(new Vec3(Math.sin(Math.toRadians(71)), 0, -Math.cos(Math.toRadians(71))), behind, 70)
				&& !InStep.lookingBack(new Vec3(1, 0, 0), behind, 70), "the look back's 70 degrees");
		assertTrue(InStep.behind(new Vec3(10, 64, 10), new Vec3(0, 0, 2), 7).equals(new Vec3(10, 64, 3)), "the spot behind");
		assertTrue(InStep.nightKey(12_000) == 0 && InStep.nightKey(11_999) == -1 && InStep.nightKey(35_999) == 0 && InStep.nightKey(36_000) == 1,
				"the night's key");
		assertTrue(InStep.night(13_000) && InStep.night(22_999) && !InStep.night(23_000) && !InStep.night(12_999), "the night");
		FogLimits.Shape shape = FogLimits.shape();
		assertTrue(InStep.fogOn(0.6F, 13_000, Optional.empty(), shape) && !InStep.fogOn(0.6F, 6_000, Optional.empty(), shape)
				&& !InStep.fogOn(0.0F, 13_000, Optional.empty(), shape), "the dusk fog");
		FogSpell spell = new FogSpell(0, 20_000, 0.6F, false);
		assertTrue(InStep.fogOn(0.0F, 6_000, Optional.of(spell), shape) && !InStep.fogOn(0.0F, 30_000, Optional.of(spell), shape), "a fog spell that counts");
		assertTrue(InStep.surface(10) && !InStep.surface(9), "the surface");
	}
}
