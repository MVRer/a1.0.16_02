package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link ConfigVersionTests} (no world needed). */
class ConfigVersionTestsUnit {
	@Test
	void pacingDefaultsAreVersionTwelve() {
		Pacing p = new Pacing();
		assertTrue(p.tracesStartMinHours == 0.4 && p.tracesStartMaxHours == 0.9, "Traces window " + p.tracesStartMinHours + "-" + p.tracesStartMaxHours);
		assertTrue(p.proximityStartMinHours == 1.75 && p.proximityStartMaxHours == 2.75, "Proximity window");
		assertTrue(p.tempoShift == 0.25 && p.paceFactor(Tempo.EARLY) == 0.75 && p.paceFactor(Tempo.VERY_LATE) == 1.25, "tempo shift");
		assertTrue(p.aloneMaxAmbient == 3 && p.tracesAmbientPerHour == 2, "Alone and Traces rates");
		assertTrue(p.proximityMinorsPerHourMin == 1.5 && p.proximityMinorsPerHourMax == 2.5, "Proximity minors");
		assertTrue(p.proximityMajorEveryHoursMin == 1.5 && p.proximityMajorEveryHoursMax == 3, "Proximity majors");
		assertTrue(p.firstAccidentMinHours == 3.5 && p.emptySessionChance == 0.1 && p.pityStartHours == 0.5, "accident, empty, pity");
		assertTrue(p.fogDriftMinSeconds == 4 && p.fogDriftMaxSeconds == 10, "fog drift seconds");
		// Unchanged by D-070 (the literal-hour tests keep them).
		assertTrue(p.joinGraceMinutes == 5 && p.minorGapMinutes == 15 && p.majorGapMinutes == 60, "gaps changed");
	}

	/** D-075: a v1.1 file (no versions, old defaults, one value changed by hand) loads into v1.2's defaults, keeps the change, writes version 1. */
	@Test
	void v11ConfigUpgradesToNewDefaultsAndKeepsChangedValues() {
		ModConfig old = new ModConfig();
		old.pacing = ConfigVersionTests.v11Pacing();
		old.pacing.tracesStartMaxHours = 2.5; // changed by hand
		old.pacing.emptySessionChance = (float) 0.2; // written back through a float: still the old default
		old.pacing.sightingMinSpacing = 250; // not part of the step: kept whatever it is
		old.sections.add("director", JsonParser.parseString("{\"aloneAmbientPerHour\": 0.3}"));
		JsonObject file = JsonParser.parseString(old.toJson()).getAsJsonObject();
		file.remove("configVersion"); // v1.1 wrote none
		assertTrue(ModConfig.parse(file.toString()).configVersion == 0, "a file without configVersion did not read as 0");

		ModConfig loaded = ModConfig.read(file.toString());
		Pacing p = loaded.pacing;
		Pacing d = new Pacing();
		assertTrue(loaded.configVersion == ModConfig.CONFIG_VERSION && ModConfig.CONFIG_VERSION == 1, "version " + loaded.configVersion);
		assertTrue(p.tracesStartMaxHours == 2.5, "the hand-changed value was replaced: " + p.tracesStartMaxHours);
		// The hand-slowed Traces window (to 2.5 h) passes v1.2's Proximity start (1.75 h): Proximity keeps the player's
		// old window, 5 to 6 h, so it never starts inside Traces (FIX-CORE, R1#2).
		assertTrue(p.proximityStartMinHours == 5 && p.proximityStartMaxHours == 6, "Proximity moved inside the slowed Traces window: "
				+ p.proximityStartMinHours + " to " + p.proximityStartMaxHours);
		assertTrue(p.tracesStartMinHours == d.tracesStartMinHours && p.tempoShift == d.tempoShift && p.aloneMaxAmbient == d.aloneMaxAmbient
				&& p.tracesAmbientPerHour == d.tracesAmbientPerHour && p.proximityMinorsPerHourMin == d.proximityMinorsPerHourMin
				&& p.proximityMinorsPerHourMax == d.proximityMinorsPerHourMax && p.proximityMajorEveryHoursMin == d.proximityMajorEveryHoursMin
				&& p.proximityMajorEveryHoursMax == d.proximityMajorEveryHoursMax && p.firstAccidentMinHours == d.firstAccidentMinHours
				&& p.pityStartHours == d.pityStartHours && p.fogDriftMinSeconds == d.fogDriftMinSeconds && p.fogDriftMaxSeconds == d.fogDriftMaxSeconds,
				"an old default was not upgraded: " + loaded.toJson());
		assertTrue(p.emptySessionChance == d.emptySessionChance, "a float-rounded old default was kept: " + p.emptySessionChance);
		assertTrue(p.sightingMinSpacing == 250 && p.joinGraceMinutes == 5, "a value outside the step changed");
		assertTrue(loaded.sections.getAsJsonObject("director").get("aloneAmbientPerHour").getAsDouble() == 0.3,
				"the root step touched a section (sections upgrade themselves)");

		JsonObject written = JsonParser.parseString(loaded.toJson()).getAsJsonObject();
		assertTrue(written.get("configVersion").getAsInt() == 1, "not written back with configVersion 1");
		assertTrue(written.getAsJsonObject("pacing").get("tracesStartMinHours").getAsDouble() == 0.4
				&& written.getAsJsonObject("pacing").get("tracesStartMaxHours").getAsDouble() == 2.5, "the written pacing");
		// Read again: nothing moves (the step runs once).
		ModConfig again = ModConfig.read(loaded.toJson());
		assertTrue(again.toJson().equals(loaded.toJson()), "a second load changed the file");
	}

	/**
	 * FIX-CORE (R1#2): the 0 to 1 step keeps the stage windows in order. Half a window set by hand keeps the whole
	 * window the player had (no minimum past its maximum); a Traces window slowed past v1.2's Proximity start keeps the
	 * old Proximity window; an untouched v1.1 file takes both new windows.
	 */
	@Test
	void theUpgradeKeepsTheStageWindowsInOrder() {
		Pacing slowStart = ConfigVersionTests.upgraded(p -> p.tracesStartMinHours = 2.0);
		assertTrue(slowStart.tracesStartMinHours == 2.0 && slowStart.tracesStartMaxHours == 3.0 && slowStart.proximityStartMinHours == 5.0
				&& slowStart.proximityStartMaxHours == 6.0, "a hand-set Traces minimum: " + ConfigVersionTests.windows(slowStart));
		Pacing lateProximity = ConfigVersionTests.upgraded(p -> p.proximityStartMinHours = 5.5);
		assertTrue(lateProximity.tracesStartMinHours == 0.4 && lateProximity.tracesStartMaxHours == 0.9 && lateProximity.proximityStartMinHours == 5.5
				&& lateProximity.proximityStartMaxHours == 6.0, "a hand-set Proximity minimum: " + ConfigVersionTests.windows(lateProximity));
		Pacing fasterTraces = ConfigVersionTests.upgraded(p -> p.tracesStartMaxHours = 1.5);
		assertTrue(fasterTraces.tracesStartMinHours == 0.4 && fasterTraces.tracesStartMaxHours == 1.5 && fasterTraces.proximityStartMinHours == 1.75
				&& fasterTraces.proximityStartMaxHours == 2.75, "a Traces maximum inside the new windows: " + ConfigVersionTests.windows(fasterTraces));
		Pacing untouched = ConfigVersionTests.upgraded(p -> {
		});
		assertTrue(untouched.tracesStartMinHours == 0.4 && untouched.tracesStartMaxHours == 0.9 && untouched.proximityStartMinHours == 1.75
				&& untouched.proximityStartMaxHours == 2.75, "an untouched file: " + ConfigVersionTests.windows(untouched));
		for (Pacing p : List.of(slowStart, lateProximity, fasterTraces, untouched)) {
			assertTrue(p.tracesStartMinHours <= p.tracesStartMaxHours && p.tracesStartMaxHours <= p.proximityStartMinHours
					&& p.proximityStartMinHours <= p.proximityStartMaxHours, "out of order: " + ConfigVersionTests.windows(p));
		}
	}

	/**
	 * FIX-CORE (R1#3): reading is lenient value by value. A value that cannot be read keeps its own default (a string in
	 * a double, a fraction in an int, a list in a number, null), everything else read from the same file or section is
	 * kept, unknown keys are skipped, a non-object part reads as its defaults, and a file that is no object is none.
	 */
	@Test
	void aWrongValueCostsOnlyThatValue() {
		Pacing d = new Pacing();
		ModConfig root = ModConfig.parse("{\"devFastDivisor\": 30, \"devFastMode\": 7, \"unknown\": 4, \"pacing\": {\"tracesStartMaxHours\": \"2h\", "
				+ "\"aloneMaxAmbient\": 1.5, \"minorGapMinutes\": [20], \"majorGapMinutes\": null, \"sightingMinSpacing\": 250, \"tempoShift\": 0.3}}");
		Pacing p = root.pacing;
		assertTrue(root.devFastDivisor == 30 && !root.devFastMode && root.configVersion == 0, "the root around a bad value");
		assertTrue(p.tracesStartMaxHours == d.tracesStartMaxHours && p.aloneMaxAmbient == d.aloneMaxAmbient && p.minorGapMinutes == d.minorGapMinutes
				&& p.majorGapMinutes == d.majorGapMinutes, "a bad value did not keep its default: " + root.toJson());
		assertTrue(p.sightingMinSpacing == 250 && p.tempoShift == 0.3, "a good value next to bad ones was lost");
		ModConfig noPacing = ModConfig.parse("{\"devFastDivisor\": 30, \"pacing\": \"fast\"}");
		assertTrue(noPacing.devFastDivisor == 30 && noPacing.pacing.tracesStartMinHours == d.tracesStartMinHours, "a pacing that is no object");
		assertTrue(ModConfig.parse("[1, 2]") == null && ModConfig.read("[1, 2]").configVersion == ModConfig.CONFIG_VERSION, "a file that is no object");

		JsonObject sections = JsonParser.parseString("{\"s\": {\"radius\": 30, \"byStage\": [0.5, \"x\"], \"mode\": \"C\", \"loud\": 3, \"periodTicks\": 4.5}, "
				+ "\"t\": 7}").getAsJsonObject();
		ConfigVersionTests.VersionedSection s = ModConfig.readSection(sections, "s", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		ConfigVersionTests.VersionedSection fresh = new ConfigVersionTests.VersionedSection();
		fresh.upgrade();
		assertTrue(s.radius == 30 && "C".equals(s.mode) && s.version == 1, "a good value in a section with bad ones was lost: radius " + s.radius
				+ ", mode " + s.mode);
		assertTrue(Arrays.equals(s.byStage, fresh.byStage) && s.loud == fresh.loud && s.periodTicks == fresh.periodTicks,
				"a bad value in a section did not keep its default: " + Arrays.toString(s.byStage) + ", loud " + s.loud + ", period " + s.periodTicks);
		ConfigVersionTests.VersionedSection notAnObject = ModConfig.readSection(sections, "t", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		assertTrue(notAnObject.radius == fresh.radius && notAnObject.version == fresh.version, "a section that is no object");
	}

	/** A file already at version 1 is never stepped again, even where it holds v1.1's numbers; a partial file fills in. */
	@Test
	void currentAndPartialConfigFilesLoad() {
		ModConfig v1 = ModConfig.read("{\"configVersion\": 1, \"pacing\": {\"tracesStartMinHours\": 1.0, \"aloneMaxAmbient\": 1}}");
		assertTrue(v1.configVersion == 1 && v1.pacing.tracesStartMinHours == 1.0 && v1.pacing.aloneMaxAmbient == 1,
				"a version 1 file was upgraded again");
		assertTrue(v1.pacing.tracesStartMaxHours == 0.9 && v1.sections != null && !v1.pacing.attentionWeights.isEmpty(), "missing keys");

		ModConfig partial = ModConfig.read("{\"pacing\": {\"aloneMaxAmbient\": 1, \"fogDriftMaxSeconds\": 12}}");
		assertTrue(partial.configVersion == 1 && partial.pacing.aloneMaxAmbient == 3 && partial.pacing.fogDriftMaxSeconds == 12
				&& partial.pacing.tracesStartMinHours == 0.4, "a partial v1.1 file: " + partial.toJson());

		ModConfig noPacing = ModConfig.read("{\"devFastMode\": false}");
		assertTrue(noPacing.configVersion == 1 && noPacing.pacing.tracesStartMinHours == 0.4, "a file without pacing");
		ModConfig empty = ModConfig.read("");
		assertTrue(empty.configVersion == 1 && empty.pacing != null && empty.sections != null, "an empty file");
	}

	@Test
	void upgradesKeepChangedValuesAndTakeNewDefaults() {
		assertTrue(ModConfig.Upgrades.keepOrNew(0.3, 0.3, 3.0) == 3.0 && ModConfig.Upgrades.keepOrNew(0.31, 0.3, 3.0) == 0.31, "double");
		assertTrue(ModConfig.Upgrades.keepOrNew((double) 0.3F, 0.3, 3.0) == 3.0, "a float-rounded double is not the old default");
		assertTrue(ModConfig.Upgrades.keepOrNew(Double.NaN, 0.3, 3.0) != 3.0, "NaN counted as the old default");
		assertTrue(ModConfig.Upgrades.keepOrNew(100_000.5, 100_000.0, 1.0) == 100_000.5, "a real edit of a large value counted as unchanged");
		assertTrue(ModConfig.Upgrades.keepOrNew(0.15F, 0.15F, 0.3F) == 0.3F && ModConfig.Upgrades.keepOrNew(0.2F, 0.15F, 0.3F) == 0.2F, "float");
		assertTrue(ModConfig.Upgrades.keepOrNew(48, 48, 24) == 24 && ModConfig.Upgrades.keepOrNew(40, 48, 24) == 40, "int");
		assertTrue(ModConfig.Upgrades.keepOrNew(100L, 100L, 160L) == 160L && ModConfig.Upgrades.keepOrNew(90L, 100L, 160L) == 90L, "long");
		assertTrue(ModConfig.Upgrades.keepOrNew(true, true, false) == false && ModConfig.Upgrades.keepOrNew(false, true, false) == false
				&& ModConfig.Upgrades.keepOrNew(false, false, true), "boolean");
		assertTrue("new".equals(ModConfig.Upgrades.keepOrNew("old", "old", "new")) && "mine".equals(ModConfig.Upgrades.keepOrNew("mine", "old", "new"))
				&& "new".equals(ModConfig.Upgrades.keepOrNew((String) null, null, "new")), "String");

		float[] stages = {0.15F, 0.9F, 0.45F};
		float[] upgraded = ModConfig.Upgrades.keepOrNew(stages, new float[] {0.15F, 0.3F, 0.45F}, new float[] {0.25F, 0.4F, 0.5F, 0.6F});
		assertTrue(Arrays.equals(upgraded, new float[] {0.25F, 0.9F, 0.5F, 0.6F}) && stages[0] == 0.15F,
				"float[] element by element: " + Arrays.toString(upgraded));
		float[] reshaped = {0.1F, 0.2F};
		assertTrue(Arrays.equals(ModConfig.Upgrades.keepOrNew(reshaped, new float[] {0.15F, 0.3F, 0.45F}, new float[] {1F, 1F, 1F}), reshaped)
				&& Arrays.equals(ModConfig.Upgrades.keepOrNew((float[]) null, new float[] {0F}, new float[] {2F}), new float[] {2F}),
				"a reshaped or missing float[]");
		assertTrue(Arrays.equals(ModConfig.Upgrades.keepOrNew(new double[] {1, 5}, new double[] {1, 2}, new double[] {3, 4}),
				new double[] {3, 5}), "double[]");

		// The director's stage tag weights: v1.1's ALONE and TRACES to D-070's, one weight changed and one removed by hand.
		Map<String, Map<String, Double>> oldDefault = new LinkedHashMap<>();
		oldDefault.put("ALONE", ConfigVersionTests.weights("SIGHTING", 0.15, "ACCIDENT", 0.0, "SCAR", 0.3, "TEXT", 0.0, "DIG", 0.3));
		oldDefault.put("TRACES", ConfigVersionTests.weights("SIGHTING", 0.35, "TEXT", 0.3));
		oldDefault.put("PROXIMITY", ConfigVersionTests.weights());
		Map<String, Map<String, Double>> newDefault = new LinkedHashMap<>();
		newDefault.put("ALONE", ConfigVersionTests.weights("SIGHTING", 0.3, "ACCIDENT", 0.0, "SCAR", 0.6, "TEXT", 0.0, "DIG", 0.6, "PERSONAL", 1.0));
		newDefault.put("TRACES", ConfigVersionTests.weights("SIGHTING", 0.5, "TEXT", 0.3));
		newDefault.put("PROXIMITY", ConfigVersionTests.weights());
		newDefault.put("TELLING", ConfigVersionTests.weights("SIGHTING", 0.03));
		Map<String, Map<String, Double>> current = new LinkedHashMap<>();
		current.put("ALONE", ConfigVersionTests.weights("SIGHTING", 0.15, "ACCIDENT", 0.0, "SCAR", 0.5, "TEXT", 0.0, "DIG", 0.3));
		current.put("TRACES", ConfigVersionTests.weights("SIGHTING", 0.35));
		current.put("PROXIMITY", ConfigVersionTests.weights("MOB", 2.0));
		Map<String, Map<String, Double>> result = ModConfig.Upgrades.tagWeights(current, oldDefault, newDefault);
		assertTrue(result.get("ALONE").equals(ConfigVersionTests.weights("SIGHTING", 0.3, "ACCIDENT", 0.0, "SCAR", 0.5, "TEXT", 0.0, "DIG", 0.6, "PERSONAL", 1.0)),
				"ALONE " + result.get("ALONE"));
		assertTrue(result.get("TRACES").equals(ConfigVersionTests.weights("SIGHTING", 0.5)), "TRACES (the removed TEXT must stay removed) " + result.get("TRACES"));
		assertTrue(result.get("PROXIMITY").equals(ConfigVersionTests.weights("MOB", 2.0)) && result.get("TELLING").equals(ConfigVersionTests.weights("SIGHTING", 0.03)),
				"PROXIMITY kept, TELLING added " + result);
		assertTrue(current.get("ALONE").get("SIGHTING") == 0.15 && !current.containsKey("TELLING"), "the current map was modified");
		assertTrue(ModConfig.Upgrades.weights(null, ConfigVersionTests.weights("A", 1.0), ConfigVersionTests.weights("A", 2.0)).equals(ConfigVersionTests.weights()),
				"a missing weight map: an entry missing where the old default had one is the player's removal");
	}

	/** A {@link ModConfig.Versioned} section is upgraded as it is read: old defaults move, changes stay, fresh defaults stay. */
	@Test
	void versionedSectionsUpgradeWhenRead() {
		JsonObject sections = JsonParser.parseString("{\"t\": {\"radius\": 48.0, \"byStage\": [0.15, 0.9], \"mode\": \"C\", \"loud\": false,"
				+ " \"periodTicks\": 300}}").getAsJsonObject();
		ConfigVersionTests.VersionedSection old = ModConfig.readSection(sections, "t", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		assertTrue(old.version == 1 && old.radius == 24 && Arrays.equals(old.byStage, new float[] {0.3F, 0.9F}) && "C".equals(old.mode)
				&& old.loud && old.periodTicks == 300, "a v0 section: " + old.radius + " " + Arrays.toString(old.byStage) + " " + old.mode);

		ConfigVersionTests.VersionedSection fresh = ModConfig.readSection(new JsonObject(), "t", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		ConfigVersionTests.VersionedSection d = new ConfigVersionTests.VersionedSection();
		assertTrue(fresh.version == 1 && fresh.radius == d.radius && Arrays.equals(fresh.byStage, d.byStage) && fresh.mode.equals(d.mode)
				&& fresh.loud == d.loud && fresh.periodTicks == d.periodTicks, "fresh defaults changed by the upgrade");

		JsonObject current = JsonParser.parseString("{\"t\": {\"version\": 1, \"radius\": 48.0, \"mode\": \"A\"}}").getAsJsonObject();
		ConfigVersionTests.VersionedSection kept = ModConfig.readSection(current, "t", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		assertTrue(kept.version == 1 && kept.radius == 48 && "A".equals(kept.mode), "a version 1 section was stepped again");

		JsonObject broken = JsonParser.parseString("{\"t\": [1, 2]}").getAsJsonObject();
		ConfigVersionTests.VersionedSection fallback = ModConfig.readSection(broken, "t", ConfigVersionTests.VersionedSection.class, ConfigVersionTests.VersionedSection::new);
		assertTrue(fallback.version == 1 && fallback.radius == 24, "an invalid section did not fall back to its defaults");
	}
}
