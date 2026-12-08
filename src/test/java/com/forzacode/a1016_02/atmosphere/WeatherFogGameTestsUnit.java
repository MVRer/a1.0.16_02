package com.forzacode.a1016_02.atmosphere;

import static com.forzacode.a1016_02.atmosphere.DuskFogGameTestsUnit.*;
import static com.forzacode.a1016_02.atmosphere.WeatherFogGameTests.DAY;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Optional;

import com.forzacode.a1016_02.core.ClientEffects;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link WeatherFogGameTests} (no world needed). */
class WeatherFogGameTestsUnit {
	@Test
	void spellFogNeverJumps() {
		AtmosphereConfig cfg = new AtmosphereConfig();
		double f = speedUp(cfg);
		for (WeatherFogGameTests.Weather weather : WeatherFogGameTests.weathers(cfg.fogWeather())) {
			for (int chunks : CHUNKS) {
				double r = chunks * 16.0;
				for (boolean rain : new boolean[] {false, true}) {
					for (double level : new double[] {0.0, 0.15, 0.45, 0.7}) {
						Curves.Fog previous = null;
						for (long t = weather.start(); t <= weather.end(); t += STEP) {
							Curves.Fog fog = frame(r, rain, level, t, weather.at(t), cfg);
							String where = String.format(Locale.ROOT, "(%s, %d chunks%s, dusk %.2f, day %d %d)", weather.name(), chunks, rain ? ", rain" : "", level,
									Math.floorDiv(t, DAY), Math.floorMod(t, DAY));
							if (previous != null) {
								assertSteps(previous, fog, r, MAX_EDGE_STEP * f, chunks >= 4 && !rain ? MAX_HAZE_STEP * f : Double.NaN, MAX_CLOUD_STEP * f,
										where);
							}
							previous = fog;
						}
						// Where the stored spell changes, the fog just before and just after is the same (the hand-over).
						for (WeatherFogGameTests.Piece piece : weather.pieces().subList(1, weather.pieces().size())) {
							Curves.Fog before = frame(r, rain, level, piece.from(), weather.at(piece.from() - 1), cfg);
							Curves.Fog after = frame(r, rain, level, piece.from(), piece.spell(), cfg);
							assertSteps(before, after, r, 0.01, Double.NaN, 0.01, "at the change of " + weather.name());
						}
					}
				}
			}
		}
	}

	/** A dusk level change (a stage change) during a fog night eases as gently as without one. */
	@Test
	void aDuskLevelChangeUnderASpellEases() {
		AtmosphereConfig cfg = new AtmosphereConfig();
		FogLimits.Shape shape = cfg.fogShape();
		FogWeatherRules.Settings s = cfg.fogWeather();
		FogSpell spell = new FogSpell(FogWeatherRules.nightFrom(1), FogWeatherRules.nightUntil(1, true), 0.65F, false);
		int length = (int) Math.round(cfg.duskLevelChangeSeconds * 20.0);
		for (long at : new long[] {DAY + 12_000, DAY + 15_000, DAY + 21_000, 2 * DAY + 3_000}) {
			for (float[] change : new float[][] {{0.15F, 0.3F}, {0.45F, 0.6F}, {0.7F, 0.0F}, {0.0F, 0.15F}}) {
				for (int chunks : CHUNKS) {
					double r = chunks * 16.0;
					DuskLevel dusk = new DuskLevel();
					dusk.set(change[0], cfg.duskHazeFullLevel, 0, length);
					dusk.set(change[1], cfg.duskHazeFullLevel, 0, length);
					Curves.Fog previous = null;
					for (int k = 0; k <= length; k += STEP) {
						long clock = at + k;
						Curves.Fog fog = DuskFogGameTests.vanilla(r, false);
						WeatherFog.shape(fog, Curves.duskAmount(dusk.level(k), clock, shape), Curves.duskHaze(clock, shape) * dusk.haze(k),
								FogLimits.spellAmount(Optional.of(spell), clock, s), 0.0, cfg);
						if (previous != null) {
							assertSteps(previous, fog, r, 2 * MAX_EDGE_STEP, Double.NaN, 2 * MAX_CLOUD_STEP,
									String.format(Locale.ROOT, "(dusk %.2f to %.2f at %d, %d chunks, tick %d)", change[0], change[1], at % DAY, chunks, k));
						}
						previous = fog;
					}
				}
			}
		}
	}

	/** Without a spell the client's fog is exactly what it was before fog weather (the dusk fog and surges only). */
	@Test
	void noSpellChangesNothing() {
		AtmosphereConfig cfg = new AtmosphereConfig();
		FogLimits.Shape shape = cfg.fogShape();
		for (int chunks : CHUNKS) {
			for (float level : new float[] {0.0F, 0.15F, 0.45F, 0.7F, 1.0F}) {
				for (long t = 0; t < DAY; t += 100) {
					for (double surge : new double[] {0.0, 0.5}) {
						double dusk = Curves.duskAmount(level, t, shape);
						double haze = Curves.duskHaze(t, shape) * Math.min(1.0, level / cfg.duskHazeFullLevel);
						Curves.Fog now = DuskFogGameTests.vanilla(chunks * 16.0, false);
						boolean shaped = WeatherFog.shape(now, dusk, haze, 0.0, surge, cfg);
						Curves.Fog before = DuskFogGameTests.vanilla(chunks * 16.0, false);
						if (dusk > 0.0 || haze > 0.0 || surge >= 1.0E-3) {
							Curves.applyDusk(before, dusk, haze, cfg.duskMinFogBlocks, cfg.heavyFogStartFraction);
							Curves.applySurge(before, surge, cfg.surgeMinFogBlocks, cfg.heavyFogStartFraction);
						}
						assertTrue(shaped == (dusk > 0.0 || haze > 0.0 || surge >= 1.0E-3) && exactly(now, before),
								String.format(Locale.ROOT, "the fog changed without a spell (%d chunks, level %.2f, t %d, surge %.1f)", chunks, level, t, surge));
					}
				}
			}
		}
		assertTrue(WeatherFog.combined(0.37, 0.0) == 0.37 && WeatherFog.combined(0.0, 0.37) == 0.37 && WeatherFog.haze(0.4, 0.0, 0.6) == 0.4,
				"zero does not give the other exactly");
	}

	/**
	 * The color lift: none without a spell at any time of day; at night it lifts vanilla's near black toward
	 * {@code fogNightColor} by {@code fogNightColorLift} times the amount, by day it greys toward {@code fogDayColor} by
	 * the amount, both growing with the amount; across sunset and sunrise and every spell above it never jumps.
	 */
	@Test
	void theColorLiftIsZeroWithoutASpellAndGrowsWithIt() {
		AtmosphereConfig cfg = new AtmosphereConfig();
		for (long t = 0; t < DAY; t += 50) {
			float[] rgb = vanillaColor(t);
			float[] copy = rgb.clone();
			WeatherFog.color(rgb, 0.0, t, cfg);
			assertTrue(java.util.Arrays.equals(rgb, copy) && WeatherFog.colorWeight(0.0, t, cfg.fogNightColorLift) == 0.0, "a lift without a spell at " + t);
		}
		assertTrue(Curves.daylight(6_000) == 1.0 && Curves.daylight(18_000) == 0.0 && Curves.daylight(Curves.SUNSET_FROM) == 1.0
				&& Curves.daylight(Curves.SUNSET_TO) == 0.0 && Curves.daylight(Curves.SUNRISE_FROM) == 0.0 && Curves.daylight(133) == 1.0, "daylight keyframes");
		double lastNight = brightness(vanillaColor(18_000));
		double lastDay = saturation(vanillaColor(6_000));
		float[] night = rgb(cfg.fogNightRgb());
		float[] grey = rgb(cfg.fogDayRgb());
		for (int i = 1; i <= 16; i++) {
			double amount = i * 0.05;
			float[] dark = vanillaColor(18_000);
			float[] base = dark.clone();
			WeatherFog.color(dark, amount, 18_000, cfg);
			assertTrue(Math.abs(WeatherFog.colorWeight(amount, 18_000, cfg.fogNightColorLift) - cfg.fogNightColorLift * amount) < 1.0E-12,
					"the night lift is not lift times the amount");
			for (int c = 0; c < 3; c++) {
				double expected = base[c] + cfg.fogNightColorLift * amount * (night[c] - base[c]);
				assertTrue(Math.abs(dark[c] - expected) < 1.0E-6, "the night color is not lifted toward the night color at " + amount);
			}
			assertTrue(brightness(dark) > lastNight, "the night fog does not get paler with the amount: " + amount);
			lastNight = brightness(dark);
			float[] day = vanillaColor(6_000);
			WeatherFog.color(day, amount, 6_000, cfg);
			assertTrue(Math.abs(WeatherFog.colorWeight(amount, 6_000, cfg.fogNightColorLift) - amount) < 1.0E-12, "the day weight is not the amount");
			assertTrue(saturation(day) < lastDay, "the day fog does not grey with the amount: " + amount);
			lastDay = saturation(day);
			for (int c = 0; c < 3; c++) {
				assertTrue(Math.abs(day[c] - grey[c]) < Math.abs(vanillaColor(6_000)[c] - grey[c]) + 1.0E-6, "the day fog moved away from the grey");
			}
		}
		// Never a jump: every spell above, across sunset, the night and sunrise.
		for (WeatherFogGameTests.Weather weather : WeatherFogGameTests.weathers(cfg.fogWeather())) {
			float[] previous = null;
			for (long t = weather.start(); t <= weather.end(); t += STEP) {
				float[] rgb = vanillaColor(t);
				WeatherFog.color(rgb, FogLimits.spellAmount(weather.at(t), t, cfg.fogWeather()), Math.floorMod(t, DAY), cfg);
				if (previous != null) {
					for (int c = 0; c < 3; c++) {
						assertTrue(Math.abs(rgb[c] - previous[c]) <= MAX_COLOR_STEP, String.format(Locale.ROOT, "the color jumps %.4f (%s, day %d %d)",
								Math.abs(rgb[c] - previous[c]), weather.name(), Math.floorDiv(t, DAY), Math.floorMod(t, DAY)));
					}
				}
				previous = rgb;
			}
		}
	}

	/**
	 * The client's sky gate (the spell is weather, outside): the sky weight at the camera is core's
	 * {@code FogLimits.skyFactor}, smoothed as vanilla smooths its rain fog (a fifth of the way per tick, never past the
	 * target, landing on it); at a sky light of 4 or less there is no spell fog at all (the frame is vanilla's, or the dusk
	 * fog's, bit for bit, and the color is untouched), from 10 the whole spell, linear between; the first frame on a level
	 * takes its weight at once.
	 */
	@Test
	void theSkyGatesTheSpellOnTheClient() {
		Mc.mod();
		AtmosphereConfig cfg = new AtmosphereConfig();
		assertTrue(Math.abs(WeatherFog.skyStep(1.0, 0.0, 1.0) - 0.8) < 1.0E-12 && WeatherFog.skyStep(0.8, 0.0, 0.0) == 0.8
				&& WeatherFog.skyStep(0.5, 1.0, 10.0) == 1.0
				&& WeatherFog.skyStep(0.9995, 1.0, 0.01) == 1.0 && WeatherFog.skyStep(0.3, 0.3, 1.0) == 0.3, "the pure smoothing");
		// Into a tunnel at 60 frames a second, then out again: a fifth of the way per tick at most, never past, there within 2 s.
		WeatherFog walker = new WeatherFog();
		assertTrue(walker.sky(15, 0.0) == 1.0, "the first frame does not take the open sky at once");
		double now = 0.0;
		for (int[] leg : new int[][] {{0, 0}, {15, 1}}) {
			double target = leg[1];
			double last = walker.sky();
			int frames = 0;
			while (walker.sky() != target && frames < 120) {
				now += 1.0 / 3.0;
				double s = walker.sky(leg[0], now);
				double step = Math.abs(s - last);
				assertTrue(Math.abs(target - s) <= Math.abs(target - last) && step <= Math.abs(target - last) * WeatherFog.SKY_EASE_PER_TICK / 3.0 + 1.0E-12
						|| s == target && Math.abs(target - last) < 2 * WeatherFog.SKY_SNAP, String.format(Locale.ROOT, "the sky weight %.5f -> %.5f (to %.0f)", last, s,
								target));
				last = s;
				frames++;
			}
			assertTrue(walker.sky() == target && frames > 20, "the sky weight did not settle smoothly on " + target + " in 2 s: " + frames + " frames");
		}

		long clock = 5 * DAY + 18_000;
		FogSpell night = new FogSpell(FogWeatherRules.nightFrom(5), FogWeatherRules.nightUntil(5, false), 0.8F, false);
		for (int light = 0; light <= 15; light++) {
			WeatherFog client = new WeatherFog();
			client.receive(new ClientEffects.FogSpell(Optional.of(night)));
			double spell = client.frame(clock, false, light, 0.0);
			double open = client.amount(clock, false);
			assertTrue(spell == open * FogLimits.skyFactor(light), "sky light " + light + ": " + spell);
			if (light <= FogLimits.SKY_NONE) {
				Curves.Fog fog = DuskFogGameTests.vanilla(192.0, false);
				float[] rgb = vanillaColor(18_000);
				float[] copy = rgb.clone();
				WeatherFog.color(rgb, spell, 18_000, cfg);
				assertTrue(spell == 0.0 && !WeatherFog.shape(fog, 0.0, 0.0, spell, 0.0, cfg) && java.util.Arrays.equals(rgb, copy),
						"spell fog at sky light " + light);
			} else if (light >= FogLimits.SKY_FULL) {
				assertTrue(spell == open && open > 0.7, "not the whole spell at sky light " + light);
			}
			assertTrue(client.frame(clock, true, light, 1.0) == 0.0, "spell fog where time is fixed");
		}
		// Walked from the open sky into a tunnel (sky light 2): the frames get there and then have exactly no spell fog.
		WeatherFog client = new WeatherFog();
		client.receive(new ClientEffects.FogSpell(Optional.of(night)));
		client.frame(clock, false, 15, 0.0);
		double fog = 1.0;
		for (int tick = 1; tick <= 60; tick++) {
			fog = client.frame(clock, false, 2, tick);
		}
		assertTrue(fog == 0.0, "spell fog left in a tunnel after 3 s: " + fog);
		client.resetSky();
		assertTrue(client.frame(clock, false, 15, 61.0) == client.amount(clock, false), "a new level does not take the open sky at once");
	}

	/** The most one channel of the fog color may move in a second (vanilla's own sunset moves it about 0.01). */
	private static final double MAX_COLOR_STEP = 0.03;

	/** The fog the client draws at this clock tick: vanilla's for this render distance, the dusk fog at rest at {@code level}, and the spell. */
	static Curves.Fog frame(double r, boolean rain, double level, long clock, Optional<FogSpell> spell, AtmosphereConfig cfg) {
		FogLimits.Shape shape = cfg.fogShape();
		double presence = level > 0.0 ? Math.min(1.0, level / cfg.duskHazeFullLevel) : 0.0;
		Curves.Fog fog = DuskFogGameTests.vanilla(r, rain);
		WeatherFog.shape(fog, Curves.duskAmount(level, clock, shape), Curves.duskHaze(clock, shape) * presence,
				FogLimits.spellAmount(spell, clock, cfg.fogWeather()), 0.0, cfg);
		return fog;
	}

	/**
	 * The spell eases in and out over 2500 and 1500 ticks where the dusk fog takes 4000 (from its start to its peak):
	 * its steps may be that much faster than the dusk fog's limits. A pop moves the fog by most of the view at once.
	 */
	static double speedUp(AtmosphereConfig cfg) {
		return (double) (cfg.duskFogPeak - cfg.duskFogStart) / Math.max(1L, Math.min(cfg.fogSpellRampTicks, cfg.fogSpellFadeTicks));
	}

	/** Vanilla's overworld fog color, modeled: the plains fog color (#c0d8ff) times the day timeline's multiplier (to #0f0f16 at night). */
	static float[] vanillaColor(long time) {
		double day = Curves.daylight(time);
		float[] base = {0xc0 / 255.0F, 0xd8 / 255.0F, 1.0F};
		float[] dark = {0x0f / 255.0F, 0x0f / 255.0F, 0x16 / 255.0F};
		float[] out = new float[3];
		for (int c = 0; c < 3; c++) {
			out[c] = (float) (base[c] * Curves.lerp(day, dark[c], 1.0));
		}
		return out;
	}

	private static float[] rgb(int color) {
		return new float[] {((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F};
	}

	private static double brightness(float[] rgb) {
		return (rgb[0] + rgb[1] + rgb[2]) / 3.0;
	}

	private static double saturation(float[] rgb) {
		return Math.max(rgb[0], Math.max(rgb[1], rgb[2])) - Math.min(rgb[0], Math.min(rgb[1], rgb[2]));
	}

	private static boolean exactly(Curves.Fog a, Curves.Fog b) {
		return a.environmentalStart == b.environmentalStart && a.environmentalEnd == b.environmentalEnd && a.renderDistanceStart == b.renderDistanceStart
				&& a.renderDistanceEnd == b.renderDistanceEnd && a.skyEnd == b.skyEnd && a.cloudEnd == b.cloudEnd;
	}
}
