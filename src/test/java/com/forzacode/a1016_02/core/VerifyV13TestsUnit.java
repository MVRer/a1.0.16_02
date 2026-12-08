package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.dig.DigConfig;
import com.forzacode.a1016_02.director.DirectorData;
import com.forzacode.a1016_02.director.PacingMemory;
import com.forzacode.a1016_02.entity.EntityConfig;
import com.forzacode.a1016_02.entity.EntityData;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifyV13Tests} (no world needed). */
class VerifyV13TestsUnit {
	/**
	 * v1.2's file with hand edits in every versioned section: each section reaches v1.3's version (director 2 to 3,
	 * which only adds two fields; atmosphere 1 to 2, which only steps the preview's {@code echoDoorVolume}, a key v1.2's
	 * file does not have; dig 1 to 2, FIX-GLIMPSE; entity 4 to 5 since the trunk fix, which only adds the trunk band's two fields's louder steps, {@link #DIG_STEPPED}), every other value the file had
	 * is kept (defaults and edits alike), and every field new in v1.3 is at its default.
	 */
	@Test
	void verifyV12ConfigLoadsInV13() throws IOException {
		JsonObject file = VerifyV13Tests.file("a1016_02_v12.json");
		JsonObject sections = file.getAsJsonObject("sections");
		Map<String, Map<String, JsonPrimitive>> edits = Map.of("director", Map.of("unfitParkMinutes", new JsonPrimitive(45.0)), "atmosphere",
				Map.of("fogGateShare", new JsonPrimitive(0.6), "caveSoundAloneRadius", new JsonPrimitive(30)), "dig",
				Map.of("ladderMinRun", new JsonPrimitive(20)), "entity", Map.of("glimpseMinDistance", new JsonPrimitive(16.0)));
		edits.forEach((section, values) -> values.forEach((key, value) -> {
			assertTrue(sections.getAsJsonObject(section).has(key), "the v1.2 file has no " + section + "." + key);
			sections.getAsJsonObject(section).add(key, value);
		}));
		ModConfig loaded = ModConfig.read(file.toString());
		List<String> wrong = new ArrayList<>();
		if (loaded.configVersion != 1) {
			wrong.add("configVersion " + loaded.configVersion);
		}
		for (VerifyV13Tests.Part part : VerifyV13Tests.VERSIONED) {
			JsonObject before = sections.getAsJsonObject(part.name());
			JsonObject after = VerifyV13Tests.read(loaded.sections, part);
			JsonObject defaults = VerifyV13Tests.read(new JsonObject(), part);
			if (after.get("version").getAsInt() != part.version()) {
				wrong.add(part.name() + ".version " + after.get("version"));
			}
			for (Map.Entry<String, JsonElement> e : before.entrySet()) {
				JsonElement expected = part.name().equals("dig") && VerifyV13Tests.DIG_STEPPED.contains(e.getKey()) ? defaults.get(e.getKey()) : e.getValue();
				if (!e.getKey().equals("version") && !VerifyV13Tests.numberEquals(expected, after.get(e.getKey()))) {
					wrong.add(part.name() + "." + e.getKey() + " was " + e.getValue() + ", now " + after.get(e.getKey()));
				}
			}
			for (String key : defaults.keySet()) {
				if (!before.has(key) && !VerifyV13Tests.numberEquals(defaults.get(key), after.get(key))) {
					wrong.add(part.name() + "." + key + " (new in v1.3) " + after.get(key) + ", default " + defaults.get(key));
				}
			}
		}
		assertTrue(wrong.isEmpty(), String.join("; ", wrong));
	}

	/**
	 * The v1.3 preview's file (INT-2's jar in {@code dist/}, written with {@code echoDoorVolume} 1.0 and
	 * {@code echoMiningFakeGapMinTicks} 8, the defaults FIX-ECHO changed to 1.6 and 10 after it): the door echo must reach
	 * R4's 1.6 (at 1.0 a door at the band's far end, 16 blocks, is silent), as D-075 steps every later default change.
	 * The fake's 8 needs no step: {@code EchoMiningCard} never plays a period under {@code FAKE_MIN_PERIOD} (10).
	 * {@code screenshotMaxFogEnd} is skipped and the new screenshot fields are at their defaults.
	 */
	@Test
	void verifyV13PreviewConfigGetsTheAudibleDoorEcho() throws IOException {
		JsonObject file = VerifyV13Tests.file("a1016_02_v13_preview1.json");
		assertTrue(file.getAsJsonObject("sections").getAsJsonObject("atmosphere").get("echoDoorVolume").getAsDouble() == 1.0,
				"the fixture is the preview's (echoDoorVolume 1.0)");
		ModConfig loaded = ModConfig.read(file.toString());
		AtmosphereConfig atmosphere = ModConfig.readSection(loaded.sections, "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		EntityConfig entity = ModConfig.readSection(loaded.sections, "entity", EntityConfig.class, EntityConfig::new);
		EntityConfig fresh = new EntityConfig();
		assertTrue(entity.screenshotMinPixels == fresh.screenshotMinPixels && entity.screenshotMinFog == fresh.screenshotMinFog,
				"the new screenshot fields: " + entity.screenshotMinPixels + ", " + entity.screenshotMinFog);
		assertTrue(Math.abs(atmosphere.echoDoorVolume - new AtmosphereConfig().echoDoorVolume) < 1.0E-6,
				"a v1.3.0-preview.1 config keeps echoDoorVolume " + atmosphere.echoDoorVolume + " (atmosphere section version "
						+ atmosphere.version + ", no step): the door echo stays silent at 16 blocks, R4's finding, for that install");
		// FIX-GLIMPSE: the preview's dig section (version 1) gets the louder steps and the lone torch.
		com.forzacode.a1016_02.dig.DigConfig dig = ModConfig.readSection(loaded.sections, "dig", com.forzacode.a1016_02.dig.DigConfig.class,
				com.forzacode.a1016_02.dig.DigConfig::new);
		com.forzacode.a1016_02.dig.DigConfig digFresh = new com.forzacode.a1016_02.dig.DigConfig();
		assertTrue(dig.version == 2 && dig.ladderVolumeFar == digFresh.ladderVolumeFar && dig.ladderGlimpseVolumeMax == digFresh.ladderGlimpseVolumeMax
				&& dig.blindStepVolume == digFresh.blindStepVolume && dig.blindTorchOtherLightRadius == 0, "the preview's dig section did not step: version "
						+ dig.version + ", far " + dig.ladderVolumeFar + ", other-light radius " + dig.blindTorchOtherLightRadius);
	}

	/**
	 * v1.2's saves load in v1.3: the v1.0 dev world's files through v1.3's codecs, then the same data in v1.2's shape
	 * (v1.3's output without the v1.3-only keys) keeps every value with v1.3's parts at none (no rechecks, no
	 * screenshot); and v1.3's own parts survive a save.
	 */
	@Test
	void verifyV12SavesLoadInV13() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		List<String> wrong = new ArrayList<>();
		HerobrineState state = HerobrineState.CODEC.parse(ops, VerifyV13Tests.fixture("state")).getOrThrow();
		UUID dev = state.players().get(0).uuid();

		// director.dat: the v1.0 pacing adopted by its player, written by v1.3, read back in v1.2's shape.
		DirectorData director = DirectorData.CODEC.parse(ops, VerifyV13Tests.fixture("director")).getOrThrow();
		assertTrue(director.memory().adoptUnowned(dev), "the v1.0 pacing was not adopted");
		CompoundTag written = (CompoundTag) DirectorData.CODEC.encodeStart(ops, director).getOrThrow();
		CompoundTag shape12 = (CompoundTag) VerifyV13Tests.v12(written);
		DirectorData director12 = DirectorData.CODEC.parse(ops, shape12).getOrThrow();
		PacingMemory pacing = director12.memory().find(dev).orElse(null);
		assertTrue(pacing != null && pacing.rechecks() == 0 && pacing.recheckFires() == 0, "v1.2 pacing's rechecks " + pacing);
		Tag again = VerifyV13Tests.v12(DirectorData.CODEC.encodeStart(ops, director12).getOrThrow());
		if (!again.equals(shape12)) {
			wrong.add("director.dat lost or changed a value: " + shape12 + " -> " + again);
		}
		// v1.3's own: a pacing's rechecks survive a save.
		CompoundTag withRechecks = written.copy();
		boolean[] put = {false};
		VerifyV13Tests.putRechecks(withRechecks, put);
		assertTrue(put[0], "no pacing tag with rechecks in " + written);
		PacingMemory rechecked = DirectorData.CODEC.parse(ops, withRechecks).getOrThrow().memory().find(dev).orElseThrow();
		assertTrue(rechecked.rechecks() == 7 && rechecked.recheckFires() == 2, "rechecks after a save " + rechecked.rechecks());

		// entity.dat: no screenshot in v1.2's shape; one recorded survives a save, and v1.2's shape drops only it.
		EntityData entity = EntityData.CODEC.parse(ops, VerifyV13Tests.fixture("entity")).getOrThrow();
		assertTrue(!entity.screenshotTaken() && entity.screenshotBy().isEmpty() && entity.screenshotDay() == -1L, "v1.0 entity screenshot");
		assertTrue(entity.recordScreenshot(dev, 3L), "the screenshot was not recorded");
		Tag entityTag = EntityData.CODEC.encodeStart(ops, entity).getOrThrow();
		EntityData entityAgain = EntityData.CODEC.parse(ops, entityTag).getOrThrow();
		assertTrue(entityAgain.screenshotTaken() && entityAgain.screenshotDay() == 3L && entityAgain.screenshotBy().equals(java.util.Optional.of(dev)),
				"the screenshot after a save: day " + entityAgain.screenshotDay() + " by " + entityAgain.screenshotBy());
		Tag entity12 = VerifyV13Tests.v12(entityTag);
		EntityData entityV12 = EntityData.CODEC.parse(ops, entity12).getOrThrow();
		assertTrue(!entityV12.screenshotTaken() && entityV12.lastGlimpseDay() == entity.lastGlimpseDay() && entityV12.glimpses() == entity.glimpses(),
				"v1.2 entity: screenshot " + entityV12.screenshotTaken());
		Tag entity12Again = VerifyV13Tests.v12(EntityData.CODEC.encodeStart(ops, entityV12).getOrThrow());
		if (!entity12Again.equals(entity12)) {
			wrong.add("entity.dat lost or changed a value: " + entity12 + " -> " + entity12Again);
		}
		assertTrue(wrong.isEmpty(), String.join("; ", wrong));
	}
}
