package com.forzacode.a1016_02.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Versioned config (D-075) and v1.2's pacing (D-070): the root's {@code configVersion}, {@link Pacing}'s step 0 to 1,
 * {@link ModConfig.Upgrades} and {@link ModConfig.Versioned} sections. Pure: nothing here reads or writes the live
 * config file. {@link FogWeatherTests} extends this.
 */
public class ConfigVersionTests extends R1ReviewCoreTests {
	/** A section with a version, as a workstream would write one: v0's defaults were radius 48, {0.15, 0.3}, "A", false. */
	public static final class VersionedSection implements ModConfig.Versioned {
		public int version = 0;
		public double radius = 24;
		public float[] byStage = {0.3F, 0.6F};
		public String mode = "B";
		public boolean loud = true;
		public long periodTicks = 400;

		@Override
		public boolean upgrade() {
			if (version >= 1) {
				return false;
			}
			VersionedSection d = new VersionedSection();
			radius = ModConfig.Upgrades.keepOrNew(radius, 48, d.radius);
			byStage = ModConfig.Upgrades.keepOrNew(byStage, new float[] {0.15F, 0.3F}, d.byStage);
			mode = ModConfig.Upgrades.keepOrNew(mode, "A", d.mode);
			loud = ModConfig.Upgrades.keepOrNew(loud, false, d.loud);
			periodTicks = ModConfig.Upgrades.keepOrNew(periodTicks, 200L, d.periodTicks);
			version = 1;
			return true;
		}
	}

	/** A v1.1 pacing: every field D-070 changed back at its v1.1 default. */
	static Pacing v11Pacing() {
		Pacing p = new Pacing();
		p.tracesStartMinHours = 1;
		p.tracesStartMaxHours = 3;
		p.proximityStartMinHours = 5;
		p.proximityStartMaxHours = 6;
		p.tempoShift = 0.4;
		p.aloneMaxAmbient = 1;
		p.tracesAmbientPerHour = 1;
		p.proximityMinorsPerHourMin = 1;
		p.proximityMinorsPerHourMax = 2;
		p.proximityMajorEveryHoursMin = 2;
		p.proximityMajorEveryHoursMax = 4;
		p.firstAccidentMinHours = 6;
		p.emptySessionChance = 0.2;
		p.pityStartHours = 1;
		p.fogDriftMinSeconds = 3;
		p.fogDriftMaxSeconds = 8;
		return p;
	}

	static Pacing upgraded(Consumer<Pacing> handEdit) {
		ModConfig old = new ModConfig();
		old.pacing = v11Pacing();
		handEdit.accept(old.pacing);
		JsonObject file = JsonParser.parseString(old.toJson()).getAsJsonObject();
		file.remove("configVersion");
		return ModConfig.read(file.toString()).pacing;
	}

	static String windows(Pacing p) {
		return "Traces " + p.tracesStartMinHours + " to " + p.tracesStartMaxHours + " h, Proximity " + p.proximityStartMinHours + " to "
				+ p.proximityStartMaxHours + " h";
	}

	static Map<String, Double> weights(Object... pairs) {
		Map<String, Double> map = new LinkedHashMap<>();
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			map.put((String) pairs[i], ((Number) pairs[i + 1]).doubleValue());
		}
		return map;
	}
}
