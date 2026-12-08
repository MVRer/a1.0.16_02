package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link GlimpseGameTests} (no world needed). */
class GlimpseGameTestsUnit {
	private static Vec3 turnedFromX(double degrees) {
		double r = Math.toRadians(degrees);
		return new Vec3(Math.cos(r), 0.0, Math.sin(r));
	}

	/**
	 * The renderer stops drawing him within 28 degrees of the camera's look or within 10 blocks, never otherwise: at the
	 * edge of a 70-degree screen (about 50 degrees off) he is drawn, near its middle never.
	 */
	@Test
	void theClientHidesHimNearTheMiddleOfTheScreen() {
		EntityConfig config = new EntityConfig();
		double hide = config.glimpseHideDegrees();
		double blocks = config.glimpseHideBlocks;
		assertTrue(hide == 28.0 && blocks == 10.0 && config.glimpseServerDegrees() == 35.0, "D-073's numbers: " + hide + " " + blocks);
		Vec3 camera = new Vec3(0.0, 65.62, 0.0);
		Vec3 look = new Vec3(1.0, 0.0, 0.0);
		for (double degrees : new double[] {0.0, 10.0, 27.5, 28.0}) {
			Vec3 center = camera.add(turnedFromX(degrees).scale(16.0));
			assertTrue(GlimpseRules.hiddenOnClient(camera, look, center, hide, blocks), "drawn " + degrees + " degrees off the look");
		}
		for (double degrees : new double[] {28.5, 35.0, 50.0, 90.0, 180.0}) {
			Vec3 center = camera.add(turnedFromX(degrees).scale(16.0));
			assertFalse(GlimpseRules.hiddenOnClient(camera, look, center, hide, blocks), "hidden " + degrees + " degrees off the look");
		}
		assertTrue(GlimpseRules.hiddenOnClient(camera, look, camera.add(turnedFromX(150.0).scale(9.5)), hide, blocks), "drawn 9.5 blocks away");
		assertTrue(Math.abs(GlimpseRules.degreesOff(camera, look.scale(3.0), camera.add(0.0, 5.0, 5.0)) - 90.0) < 1.0E-9, "a look of any length");
		// The server's 35 degrees take him first: everything the client would hide, the server removes.
		assertTrue(config.glimpseServerDegrees() > hide, "the server's angle is not wider than the client's");
		assertTrue(GlimpseRules.closedOn(16.0, 14.0, 2.0) && !GlimpseRules.closedOn(16.0, 14.5, 2.0) && !GlimpseRules.closedOn(Double.NaN, 1.0, 2.0),
				"the 2-block approach");
	}

	/**
	 * A fog day or a morning carry-over is not clear daylight; in that daytime fog the cow and close come (and the others
	 * of the list) while the ridge and the light stay out. Without a spell clear daylight still blocks every one, and
	 * rain still lets every one through as before.
	 */
	@Test
	void daytimeFogLetsSomeSightingsThrough() {
		Mc.boot();
		EntityConfig config = new EntityConfig();
		long day = 7;
		FogSpell fogDay = new FogSpell(FogWeatherRules.dayFrom(day), FogWeatherRules.dayUntil(day), 0.5F, false);
		FogSpell carryOver = new FogSpell(FogWeatherRules.nightFrom(day - 1), FogWeatherRules.nightUntil(day - 1, true), 0.6F, true);
		long noon = day * 24000L + 6000L;
		long morning = day * 24000L + 3000L;
		assertTrue(SightingRules.fogWeather(Optional.of(fogDay), noon) && SightingRules.fogWeather(Optional.of(carryOver), morning),
				"the spells are not on");
		assertFalse(SightingRules.fogWeather(Optional.of(carryOver), noon) || SightingRules.fogWeather(Optional.empty(), noon),
				"a spell that is over (or none) counts as fog");
		for (long clock : new long[] {noon, morning}) {
			long time = clock % 24000L;
			boolean fog = SightingRules.fogWeather(Optional.of(clock == noon ? fogDay : carryOver), clock);
			assertFalse(SightingRules.clearDaylight(time, false, fog, config), "daytime fog counts as clear daylight at " + time);
			assertTrue(SightingRules.daytimeFog(time, false, fog, config), "no daytime fog at " + time);
			for (Variant variant : Variant.cards()) {
				if (variant.dimension() != net.minecraft.world.level.Level.OVERWORLD || variant == Variant.LAST_ONE) {
					continue;
				}
				Optional<String> why = SightingRules.daylight(variant, time, false, fog, config);
				boolean listed = variant == Variant.COW || variant == Variant.WALKS_AWAY || variant == Variant.BETWEEN_TRUNKS
						|| variant == Variant.ACROSS_WATER || variant == Variant.CLOSE;
				assertTrue(why.isEmpty() == listed, variant + " in daytime fog at " + time + ": " + why.orElse("may come"));
			}
		}
		assertTrue(SightingRules.daylight(Variant.RIDGE, 6000, false, true, config).orElse("").equals("not in daytime fog"), "the ridge in daytime fog");
		for (Variant variant : Variant.cards()) {
			assertTrue(SightingRules.daylight(variant, 6000, false, false, config).orElse("").equals("clear daylight"),
					variant + " in clear daylight without a spell");
			assertTrue(SightingRules.daylight(variant, 6000, true, false, config).isEmpty(), variant + " refused in the rain at noon");
			assertTrue(SightingRules.daylight(variant, 18000, false, true, config).isEmpty(), variant + " refused on a fog night");
		}
		assertTrue(SightingRules.clearDaylight(6000, false, false, config) == SightingRules.clearDaylight(6000, false, config),
				"without a spell the rule changed");
	}

	/**
	 * A version 3 section (v1.1) reads as the current version (4 for v1.2, 5 since the trunk fix): the glimpse's new values
	 * at their defaults, every value the player set kept; a fresh section changes nothing but its version.
	 */
	@Test
	void aVersion3EntitySectionUpgradesToTheCurrentVersion() {
		JsonObject sections = JsonParser.parseString("{\"entity\": {\"version\": 3, \"approachBlocks\": 7.0, \"closeMinDistance\": 20.0,"
				+ " \"eyeStyle\": \"GLOW\", \"minDistance\": 10.0}}").getAsJsonObject();
		EntityConfig read = ModConfig.readSection(sections, "entity", EntityConfig.class, EntityConfig::new);
		EntityConfig defaults = new EntityConfig();
		assertTrue(read.version == EntityConfig.CURRENT_VERSION && EntityConfig.CURRENT_VERSION == 5, "version " + read.version);
		assertTrue(read.approachBlocks == 7.0 && read.closeMinDistance == 20.0 && read.eyeStyle() == EyeStyle.GLOW && read.minDistance == 10.0,
				"a value the player set was lost: " + read.approachBlocks + " " + read.closeMinDistance + " " + read.eyeStyle());
		assertTrue(read.glimpseMinDistance == 14 && read.glimpseHideDegrees == 28 && read.glimpseHideBlocks == 10 && read.glimpseServerDegrees == 35
				&& read.glimpseApproachBlocks == 2 && read.glimpseSeenSeconds == 3 && read.glimpseWaitSeconds == 10 && read.glimpseMaxLight == 3,
				"the glimpse's defaults are missing");
		assertTrue(read.glimpseMinDistance == defaults.glimpseMinDistance && read.stareSeconds == defaults.stareSeconds, "a default moved");
		EntityConfig fresh = new EntityConfig();
		assertTrue(fresh.upgrade() && fresh.version == EntityConfig.CURRENT_VERSION && fresh.approachBlocks == defaults.approachBlocks
				&& fresh.closeMinDistance == defaults.closeMinDistance, "a fresh section changed");
		assertFalse(read.upgrade(), "upgraded twice");
		// Never under 8 blocks, whatever the file says.
		EntityConfig bad = new EntityConfig();
		bad.glimpseMinDistance = 3;
		bad.glimpseHideDegrees = Double.NaN;
		assertTrue(bad.glimpseMinDistance() == EntityConfig.MIN_DISTANCE_FLOOR && bad.glimpseHideDegrees() == 28.0, "bad glimpse values not tamed");
	}
}
