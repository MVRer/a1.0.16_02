package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;

import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link R5ScreenshotReviewTests} (no world needed). */
class R5ScreenshotReviewTestsUnit {
	private static final Vec3 EYE = new Vec3(0.5, 65.62, 0.5);

	private static final ScreenshotSpot.Ground FLAT = (x, z) -> OptionalDouble.of(64.0);

	private static final ScreenshotSpot.Sight OPEN = (from, to) -> true;

	/** Looking south and level, the default 70-degree field of view, a 1920x1080 frame. */
	private static ScreenshotSpot.View view() {
		return new ScreenshotSpot.View(EYE, 0.0F, 0.0F, 70.0, 1920.0 / 1080.0, 1080);
	}

	/**
	 * The client's two steps for this drawn fog end and fog flag: the conditions, then the spot. (FIX-SHOT: the
	 * conditions take the server's weather fog end too; here it is the drawn one, so nothing reads as pulled in.)
	 */
	private static Optional<ScreenshotSpot.Spot> clientSpot(double fogEnd, boolean fogOn, long seed) {
		EntityConfig config = EntityConfig.get();
		if (ScreenshotRules.clientConditions(true, false, false, true, 15, config.screenshotMinSkyLight, false, false, fogOn, fogEnd, fogEnd)
				.isPresent()) {
			return Optional.empty();
		}
		return ScreenshotSpot.find(view(), fogEnd, config.screenshotSpot(), FLAT, OPEN, RandomSource.create(seed));
	}

	/**
	 * Every sighting stands at least {@code minDistance} (12, D-035) from the player; the screenshot has no floor. With
	 * Blindness outdoors (a suspicious stew of azure bluet) vanilla's fog end is 5 blocks, a fog surge pulls it to
	 * {@code surgeMinFogBlocks} 10, Darkness to 15: each is "fog inside 160", so the conditions pass and he is put
	 * 0.6 to 0.75 of it away, at arm's length (3 to 4 blocks with Blindness), into the one picture of the world.
	 * (FIX-SHOT: render distance alone no longer counts as fog, and Blindness, Darkness or a surge make the arm wait;
	 * the scenario is now one where they went unnoticed, weather fog on and the drawn fog that near, and the floor holds.)
	 */
	@Test
	void theScreenshotNeverPutsHimNearerThanAnySighting() {
		double floor = EntityConfig.get().minDistance();
		List<String> near = new ArrayList<>();
		for (double fogEnd : new double[] {5.0, 10.0, 15.0}) {
			assertTrue(ScreenshotRules.clientConditions(true, false, false, true, 15, 10, false, false, true, fogEnd, fogEnd).isEmpty(),
					"the scenario: a fog end of " + fogEnd + " passes the conditions");
			for (int seed = 0; seed < 20; seed++) {
				Optional<ScreenshotSpot.Spot> spot = clientSpot(fogEnd, true, seed);
				if (spot.isPresent() && spot.get().distance() < floor) {
					near.add(String.format(Locale.ROOT, "fog end %.0f -> %.2f blocks", fogEnd, spot.get().distance()));
					break;
				}
			}
		}
		assertTrue(near.isEmpty(), "he is put nearer than minDistance " + floor + ": " + near);
	}

	/**
	 * Every sighting stands at most {@code maxSpawnDistance} (192) away, whatever the render distance; the screenshot
	 * has no cap. At render distance 32, a Traces night's dusk fog (0.3 at the night weight 0.55: 0.165, over the flag's
	 * 0.1) turns the server's fog flag on while the fog the client draws ends about 310 blocks out, so the conditions
	 * pass and he stands 186 to 232 blocks away: about 7 pixels tall in a 1080p frame, the once-per-world screenshot
	 * spent on a speck.
	 */
	@Test
	void theScreenshotNeverPutsHimFartherThanAnySighting() {
		Mc.boot();
		FogLimits.Shape shape = FogLimits.Shape.DEFAULT;
		long night = 18000L;
		double amount = ScreenshotRules.fogAmount(0.3F, night, shape, 0.0, 15);
		boolean fogOn = ScreenshotRules.fogOn(amount, EntityConfig.get().screenshotFogOnAmount);
		double fogEnd = FogLimits.of(32, 32, 0.3F, night, shape).fogEnd();
		assertTrue(fogOn && fogEnd > 160.0, String.format(Locale.ROOT, "the scenario: fog on %s (amount %.3f), fog end %.0f", fogOn, amount, fogEnd));
		double cap = EntityConfig.get().maxSpawnDistance;
		List<String> far = new ArrayList<>();
		for (int seed = 0; seed < 20 && far.isEmpty(); seed++) {
			Optional<ScreenshotSpot.Spot> spot = clientSpot(fogEnd, fogOn, seed);
			if (spot.isPresent() && spot.get().distance() > cap) {
				ScreenshotSpot.Spot s = spot.get();
				ScreenshotSpot.Screen feet = view().project(s.feet());
				ScreenshotSpot.Screen head = view().project(s.feet().add(0.0, ScreenshotSpot.BODY_HEIGHT, 0.0));
				far.add(String.format(Locale.ROOT, "%.0f blocks, %.1f px tall at 1080p", s.distance(), (feet.y() - head.y()) * 1080.0));
			}
		}
		assertTrue(far.isEmpty(), "he is put farther than maxSpawnDistance " + cap + ": " + far);
	}
}
