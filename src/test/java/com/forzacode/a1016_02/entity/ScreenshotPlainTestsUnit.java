package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link ScreenshotPlainTests} (no world needed). */
class ScreenshotPlainTestsUnit {
	private static final Vec3 EYE = new Vec3(0.5, 65.62, 0.5);

	private static final ScreenshotSpot.Ground FLAT = (x, z) -> OptionalDouble.of(64.0);

	private static final ScreenshotSpot.Sight OPEN = (from, to) -> true;

	private static final ScreenshotSpot.Settings S = ScreenshotSpot.Settings.DEFAULT;

	/** Proximity's dusk fog level (atmosphere's {@code duskFogByStage[2]}) and a clear night's time of day. */
	private static final float PROXIMITY_DUSK = 0.45F;

	private static final long NIGHT = 18000L;

	/** Looking south and a little down, this field of view, a 16:10 frame this many pixels tall. */
	private static ScreenshotSpot.View view(double fov, int height) {
		return new ScreenshotSpot.View(EYE, 0.0F, 8.0F, fov, 1.6, height);
	}

	/** The band before FIX-PLAIN: 0.6 to 0.75 of the fog end, refused when his reach or the cap is nearer than 0.6 of it. */
	private static ScreenshotSpot.Band oldBand(ScreenshotSpot.View view, ScreenshotSpot.Fog fog) {
		double end = fog.visibleEnd();
		double start = fog.visibleStart();
		double fogged = start < end ? start + S.minFog() * (end - start) : end;
		double near = Math.max(S.nearShare() * end, Math.max(S.minDistance(), fogged));
		double far = Math.min(S.farShare() * end, Math.min(S.maxDistance(), view.reach(S.minPixels(), S.edgeMin())));
		return new ScreenshotSpot.Band(near, far);
	}

	/**
	 * The playtest's scene on the client: Proximity's clear night at 16 chunks ends the fog where the server says (about
	 * 142 blocks), so nothing reads as a surge; the old band was empty in a 1080-pixel frame at 70 degrees (0.6 of the
	 * fog end, 85, past his reach of about 80); now the band ends at his reach and starts at 0.8 of it, and every spot on
	 * flat ground is 24 pixels tall or more, 12 blocks or more away, never past the reach, and at least a tenth fogged
	 * (here about half: the environmental fog runs from the camera to the dusk fog's end).
	 */
	@Test
	void aClearProximityNightAtSixteenChunksHasASpot() {
		Mc.boot();
		ScreenshotSpot.Fog fog = ScreenshotPlainTests.drawnDuskFog(PROXIMITY_DUSK, NIGHT, 16);
		double weather = FogLimits.of(16, 16, PROXIMITY_DUSK, NIGHT, AtmosphereConfig.get().fogShape()).fogEnd();
		assertTrue(Math.abs(fog.visibleEnd() - weather) < 1.0E-3 && weather > 135.0 && weather < 150.0,
				"the scenario: the drawn fog end " + fog.visibleEnd() + ", the weather's " + weather);
		assertFalse(ScreenshotRules.pulledIn(fog.visibleEnd(), weather), "a normal night reads as a surge");
		assertTrue(ScreenshotRules.clientConditions(true, false, false, true, 15, 10, false, false, true, fog.visibleEnd(), weather).isEmpty(),
				"a normal night fails the conditions");

		ScreenshotSpot.View hd = view(70.0, 1080);
		double reach = hd.reach(S.minPixels(), S.edgeMin());
		assertTrue(oldBand(hd, fog).isEmpty() && reach < S.nearShare() * weather, String.format(Locale.ROOT,
				"the old band was not empty: %s, reach %.1f, 0.6 of the fog end %.1f", oldBand(hd, fog), reach, S.nearShare() * weather));
		ScreenshotSpot.Band band = ScreenshotSpot.band(hd, fog, S);
		assertTrue(!band.isEmpty() && Math.abs(band.far() - reach) < 1.0E-9 && Math.abs(band.near() - 0.8 * reach) < 1.0E-6,
				"the band does not slide in to his reach " + reach + ": " + band);
		for (int seed = 0; seed < 30; seed++) {
			ScreenshotSpot.Search search = ScreenshotSpot.search(hd, fog, S, FLAT, OPEN, RandomSource.create(seed));
			assertTrue(search.spot().isPresent(), "no spot on a clear Proximity night, seed " + seed + ": " + search.why());
			ScreenshotSpot.Spot s = search.spot().get();
			assertTrue(s.pixels() >= S.minPixels() && s.distance() >= S.minDistance() && s.distance() <= reach + 1.0 && s.fog() >= S.minFog()
					&& s.fog() > 0.3 && search.why().isEmpty(), "spot " + s);
		}
	}

	/**
	 * His distance follows the frame: at Mariano's Retina picture (3024x1898) he may stand in the plain band (0.6 to
	 * 0.75 of the fog end); a wider field of view or a smaller picture brings him nearer, never under 12 blocks and
	 * never under 24 pixels; a picture so small that 24 pixels means nearer than 12 has no spot, and says so.
	 */
	@Test
	void hisDistanceFollowsTheFieldOfViewAndThePicture() {
		Mc.boot();
		ScreenshotSpot.Fog fog = ScreenshotPlainTests.drawnDuskFog(PROXIMITY_DUSK, NIGHT, 16);
		double end = fog.visibleEnd();
		ScreenshotSpot.View retina = new ScreenshotSpot.View(EYE, 0.0F, 8.0F, 70.0, 3024.0 / 1898.0, 1898);
		ScreenshotSpot.Band plain = ScreenshotSpot.band(retina, fog, S);
		assertTrue(Math.abs(plain.near() - 0.6 * end) < 1.0E-6 && Math.abs(plain.far() - 0.75 * end) < 1.0E-6, "the Retina band: " + plain);
		double lastFar = Double.POSITIVE_INFINITY;
		for (double fov : new double[] {70.0, 90.0, 110.0}) {
			for (int height : new int[] {1080, 720, 480}) {
				ScreenshotSpot.View v = view(fov, height);
				ScreenshotSpot.Band band = ScreenshotSpot.band(v, fog, S);
				assertTrue(!band.isEmpty() && band.near() >= S.minDistance() && band.far() <= v.reach(S.minPixels(), S.edgeMin()) + 1.0E-9,
						"fov " + fov + ", " + height + " px: " + band);
				boolean found = false;
				for (int seed = 0; seed < 10; seed++) {
					Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(v, fog, S, FLAT, OPEN, RandomSource.create(seed));
					assertTrue(spot.map(s -> v.pixelsTall(s.feet()) >= S.minPixels() && s.distance() >= S.minDistance()).orElse(true),
							"fov " + fov + ", " + height + " px: " + spot);
					found |= spot.isPresent();
				}
				assertTrue(found, "no spot at fov " + fov + ", " + height + " px in " + band);
				if (height == 1080) {
					assertTrue(band.far() < lastFar, "a wider field of view does not bring him nearer: " + band);
					lastFar = band.far();
				}
			}
		}
		ScreenshotSpot.View tiny = view(110.0, 200);
		ScreenshotSpot.Search none = ScreenshotSpot.search(tiny, fog, S, FLAT, OPEN, RandomSource.create(1));
		assertTrue(none.spot().isEmpty() && none.band().isEmpty() && none.why().startsWith("no distance fits") && none.why().contains("reach"),
				"a 200-pixel picture: " + none);
	}

	/**
	 * Looking down from a height he is foreshortened: a level view's reach is too far. From 36 blocks above flat ground
	 * (looking 25 degrees down) he is under 24 pixels everywhere in the band, so a try walks nearer along its column and
	 * finds him nearer than the band, still 24 pixels or more and never under the floor; from 46 blocks up at the creative flying field of view (77 degrees, the
	 * dev client's) he is under 24 pixels everywhere, so there is no spot and the reason says so.
	 */
	@Test
	void fromAHillHeStandsNearerAndNeverSmall() {
		Mc.boot();
		ScreenshotSpot.Fog fog = ScreenshotPlainTests.drawnDuskFog(PROXIMITY_DUSK, NIGHT, 16);
		ScreenshotSpot.View hill = new ScreenshotSpot.View(new Vec3(0.5, 100.62, 0.5), 0.0F, 25.0F, 70.0, 1.6, 1080);
		ScreenshotSpot.Band band = ScreenshotSpot.band(hill, fog, S);
		double floor = Math.max(S.minDistance(), fog.coversFrom(S.minFog()));
		int found = 0;
		for (int seed = 0; seed < 20; seed++) {
			ScreenshotSpot.Search search = ScreenshotSpot.search(hill, fog, S, FLAT, OPEN, RandomSource.create(seed));
			if (search.spot().isPresent()) {
				ScreenshotSpot.Spot s = search.spot().get();
				assertTrue(hill.pixelsTall(s.feet()) >= S.minPixels() && s.distance() < band.near() && s.distance() >= floor - 1.0E-9
						&& s.fog() >= S.minFog(), "from the hill: " + s + " in " + band);
				found++;
			}
		}
		assertTrue(found >= 10, "from the hill only " + found + " of 20 found a spot");
		ScreenshotSpot.View high = new ScreenshotSpot.View(new Vec3(0.5, 111.62, 0.5), 0.0F, 20.0F, 77.0, 16.0 / 9.0, 1080);
		ScreenshotSpot.Search none = ScreenshotSpot.search(high, fog, S, FLAT, OPEN, RandomSource.create(3));
		assertTrue(none.spot().isEmpty() && none.why().contains("too small in the picture"), "from 46 blocks up: " + none);
	}

	/**
	 * Fogged by each fog on its own: the drawn fog covers a point with the larger of the environmental and the
	 * render-distance fog, so where their ends differ by a hair (floats) the band never waits for the later start of the
	 * one with the nearer end. The old band took that start (about 106 blocks here) and left one block of band.
	 */
	@Test
	void theFogCoversHimFromTheNearerOfTheTwoFogs() {
		ScreenshotSpot.Fog fog = ScreenshotPlainTests.drawnDuskFog(PROXIMITY_DUSK, NIGHT, 16);
		double end = fog.visibleEnd();
		ScreenshotSpot.Fog hair = new ScreenshotSpot.Fog(0.0, end + 1.0E-3, fog.renderDistanceStart(), end);
		assertTrue(hair.visibleStart() > 0.6 * end && Math.abs(hair.coversFrom(0.1) - 0.1 * (end + 1.0E-3)) < 1.0E-9,
				"the scenario: visible start " + hair.visibleStart() + ", covered from " + hair.coversFrom(0.1));
		ScreenshotSpot.View retina = new ScreenshotSpot.View(EYE, 0.0F, 8.0F, 70.0, 3024.0 / 1898.0, 1898);
		assertTrue(oldBand(retina, hair).far() - oldBand(retina, hair).near() < 2.0, "the old band was wide: " + oldBand(retina, hair));
		ScreenshotSpot.Band band = ScreenshotSpot.band(retina, hair, S);
		assertTrue(Math.abs(band.near() - 0.6 * end) < 1.0E-3 && Math.abs(band.far() - 0.75 * end) < 1.0E-3, "the band: " + band);
		assertTrue(new ScreenshotSpot.Fog(0.0, 1024.0, 230.4, 256.0).coversFrom(0.1) == 102.4
				&& new ScreenshotSpot.Fog(1000.0, 2000.0, 10.0, 20.0).coversFrom(0.5) == 15.0
				&& Double.isNaN(new ScreenshotSpot.Fog(0.0, Double.NaN, 0.0, -1.0).coversFrom(0.1)), "coversFrom");
	}

	/**
	 * A search that finds nothing says why: no ground (64 tries, each "no ground to stand on"), every head hidden, or a
	 * fog that only starts past his reach; and a found spot says nothing. The reason the payload carries round-trips and
	 * a state without one has "".
	 */
	@Test
	void aSearchThatFindsNothingSaysWhy() {
		Mc.boot();
		ScreenshotSpot.Fog fog = ScreenshotPlainTests.drawnDuskFog(PROXIMITY_DUSK, NIGHT, 16);
		ScreenshotSpot.View hd = view(70.0, 1080);
		ScreenshotSpot.Search noGround = ScreenshotSpot.search(hd, fog, S, (x, z) -> OptionalDouble.empty(), OPEN, RandomSource.create(2));
		assertTrue(noGround.spot().isEmpty() && noGround.why().startsWith("no spot in 64 tries") && noGround.why().contains("no ground to stand on"),
				"no ground: " + noGround.why());
		ScreenshotSpot.Search hidden = ScreenshotSpot.search(hd, fog, S, FLAT, (from, to) -> false, RandomSource.create(2));
		assertTrue(hidden.spot().isEmpty() && hidden.why().contains("his head or chest hidden"), "hidden: " + hidden.why());
		ScreenshotSpot.Search late = ScreenshotSpot.search(hd, new ScreenshotSpot.Fog(0.0, 2000.0, 180.0, 200.0), S, FLAT, OPEN, RandomSource.create(2));
		assertTrue(late.spot().isEmpty() && late.why().startsWith("no distance fits"), "a late fog: " + late.why());
		ScreenshotSpot.Search none = ScreenshotSpot.search(hd, new ScreenshotSpot.Fog(Double.NaN, Double.NaN, Double.NaN, Double.NaN), S, FLAT, OPEN,
				RandomSource.create(2));
		assertTrue(none.why().equals("no visible fog end in the frame"), "no fog end: " + none.why());
		ScreenshotSpot.Search found = ScreenshotSpot.search(hd, fog, S, FLAT, OPEN, RandomSource.create(2));
		assertTrue(found.spot().isPresent() && found.why().isEmpty() && ScreenshotSpot.emptyBand(hd, fog, S).isEmpty(), "found: " + found);

		ScreenshotStatePayload paused = new ScreenshotStatePayload(false, true, 142.5F, 3, "he is out somewhere");
		ByteBuf buf = Unpooled.buffer();
		try {
			ScreenshotStatePayload.CODEC.encode(buf, paused);
			ScreenshotStatePayload back = ScreenshotStatePayload.CODEC.decode(buf);
			assertTrue(back.equals(paused) && buf.readableBytes() == 0, "round trip: " + back);
		} finally {
			buf.release();
		}
		assertTrue(new ScreenshotStatePayload(true, false, 1.0F, 1).paused().isEmpty() && ScreenshotStatePayload.OFF.paused().isEmpty()
				&& new ScreenshotStatePayload(false, false, 0.0F, 1, "x".repeat(400)).paused().length() == ScreenshotStatePayload.MAX_PAUSED, "the reason");
	}
}
