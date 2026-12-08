package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link BlindGameTests} (no world needed). */
class BlindGameTestsUnit {
	/**
	 * D-075: the blind fields are new fields without a step: a version 1 section without them reads their defaults; it
	 * steps to version 2 (FIX-GLIMPSE), which leaves fields it does not have at their (new) defaults.
	 */
	@Test
	void aDigSectionWithoutTheBlindFieldsReadsTheirDefaults() {
		JsonObject sections = JsonParser.parseString("{\"dig\": {\"version\": 1, \"ladderMinRun\": 20, \"homeRadius\": 24}}").getAsJsonObject();
		DigConfig read = ModConfig.readSection(sections, "dig", DigConfig.class, DigConfig::new);
		DigConfig defaults = new DigConfig();
		assertTrue(read.version == 2 && DigConfig.CURRENT_VERSION == 2 && read.ladderMinRun == 20, "version " + read.version);
		assertTrue(read.blindMinSeconds == 1.5 && read.blindNoCombatSeconds == 30 && read.blindStepBackMin == 3 && read.blindStepBackMax == 5
				&& read.blindTorchMinDistance == 6 && read.blindTorchMaxDistance == 20 && read.blindTorchOtherLightRadius == 0 && read.blindTorchBedRadius == 6
				&& read.blindDoorMinDistance == 4 && read.blindDoorMaxDistance == 12 && read.blindStepVolume == defaults.blindStepVolume
				&& read.blindDoorVolume == defaults.blindDoorVolume, "the blind fields are not their defaults");
		assertFalse(read.upgrade(), "a version 2 section upgraded");
	}
}
