package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link GlimpseFeedbackTests} (no world needed). */
class GlimpseFeedbackTestsUnit {
	/**
	 * D-075, FIX-GLIMPSE: dig section version 2 steps v1.3's volumes and the blind torch's other-light radius to the new
	 * defaults only where they still equal v1.3's (a hand edit stays), adds the dark fields at their defaults, and a
	 * version 2 section is left alone.
	 */
	@Test
	void aV13DigSectionStepsToVersionTwo() {
		DigConfig d = new DigConfig();
		assertTrue(DigConfig.CURRENT_VERSION == 2 && d.blindTorchOtherLightRadius == 0 && d.ladderDarkFrom == 6 && d.ladderDarkTo == 24
				&& d.ladderGlimpseMaxTorches == 8, "the defaults");
		JsonObject v13 = JsonParser.parseString("{\"dig\": {\"version\": 1, \"ladderVolumeFar\": 0.7, \"ladderVolumeNear\": 0.9, \"ladderGlimpseVolumeMax\": 1.3,"
				+ " \"blindStepVolume\": 0.5, \"blindTorchOtherLightRadius\": 8, \"ladderMinRun\": 20}}").getAsJsonObject();
		DigConfig stepped = ModConfig.readSection(v13, "dig", DigConfig.class, DigConfig::new);
		assertTrue(stepped.version == 2 && stepped.ladderVolumeFar == 1.5F && stepped.ladderVolumeNear == 1.0F && stepped.ladderGlimpseVolumeMax == 1.8F
				&& stepped.blindStepVolume == 1.0F && stepped.blindTorchOtherLightRadius == 0 && stepped.ladderMinRun == 20 && stepped.ladderDarkTo == 24
				&& stepped.ladderGlimpseMaxTorches == 8, "v1.3's defaults were not stepped");
		JsonObject edited = JsonParser.parseString("{\"dig\": {\"version\": 1, \"ladderVolumeFar\": 0.8, \"ladderVolumeNear\": 0.95, \"ladderGlimpseVolumeMax\": 1.5,"
				+ " \"blindStepVolume\": 0.6, \"blindTorchOtherLightRadius\": 12}}").getAsJsonObject();
		DigConfig kept = ModConfig.readSection(edited, "dig", DigConfig.class, DigConfig::new);
		assertTrue(kept.version == 2 && kept.ladderVolumeFar == 0.8F && kept.ladderVolumeNear == 0.95F && kept.ladderGlimpseVolumeMax == 1.5F
				&& kept.blindStepVolume == 0.6F && kept.blindTorchOtherLightRadius == 12, "a hand edit was stepped");
		JsonObject two = JsonParser.parseString("{\"dig\": {\"version\": 2, \"blindTorchOtherLightRadius\": 8, \"ladderVolumeFar\": 0.7}}").getAsJsonObject();
		DigConfig left = ModConfig.readSection(two, "dig", DigConfig.class, DigConfig::new);
		assertTrue(left.blindTorchOtherLightRadius == 8 && left.ladderVolumeFar == 0.7F && !left.upgrade(), "a version 2 section was stepped");
	}
}
