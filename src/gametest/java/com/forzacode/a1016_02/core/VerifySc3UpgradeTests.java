package com.forzacode.a1016_02.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.forzacode.a1016_02.accident.AccidentConfig;
import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.dig.DigConfig;
import com.forzacode.a1016_02.director.DirectorConfig;
import com.forzacode.a1016_02.ending.EndingConfig;
import com.forzacode.a1016_02.ending.d.EndingDConfig;
import com.forzacode.a1016_02.entity.EntityConfig;
import com.forzacode.a1016_02.lore.LoreConfig;
import com.forzacode.a1016_02.world.WorldConfig;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * R3-V: a 1.5.0 install's config read by this build. {@code review/a1016_02_v15_sc1.json} is the file 1.5.0 writes
 * (the 1.5.0-self-created.1 jar's class defaults, each section's version stamped as that build stamps it). Every
 * default changed since must reach the file through an upgrade step, and every value a player changed must stay.
 */
public class VerifySc3UpgradeTests {
	private static final Gson GSON = new Gson();

	/** Every section a 1.5.0 file has, and those this build added, by name: the base mod's and the layer's. */
	static Map<String, VerifyScSpoilerTests.Section> sections() {
		Map<String, VerifyScSpoilerTests.Section> all = new LinkedHashMap<>();
		all.put("accident", new VerifyScSpoilerTests.Section(AccidentConfig.class, AccidentConfig::new, 0));
		all.put("atmosphere", new VerifyScSpoilerTests.Section(AtmosphereConfig.class, AtmosphereConfig::new, 0));
		all.put("dig", new VerifyScSpoilerTests.Section(DigConfig.class, DigConfig::new, 0));
		all.put("director", new VerifyScSpoilerTests.Section(DirectorConfig.class, DirectorConfig::new, 0));
		all.put("ending", new VerifyScSpoilerTests.Section(EndingConfig.class, EndingConfig::new, 0));
		all.put("ending_d", new VerifyScSpoilerTests.Section(EndingDConfig.class, EndingDConfig::new, 0));
		all.put("entity", new VerifyScSpoilerTests.Section(EntityConfig.class, EntityConfig::new, 0));
		all.put("lore", new VerifyScSpoilerTests.Section(LoreConfig.class, LoreConfig::new, 0));
		all.put("world", new VerifyScSpoilerTests.Section(WorldConfig.class, WorldConfig::new, 0));
		all.putAll(VerifyScSpoilerTests.sections());
		return all;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static JsonObject read(JsonObject sections, String name, VerifyScSpoilerTests.Section section) {
		Object value = ModConfig.readSection(sections, name, (Class) section.type(), (Supplier) section.fresh());
		return GSON.toJsonTree(value).getAsJsonObject();
	}

	static boolean same(JsonElement a, JsonElement b) {
		if (a == null || b == null) {
			return a == b;
		}
		if (a.isJsonPrimitive() && b.isJsonPrimitive() && a.getAsJsonPrimitive().isNumber() && b.getAsJsonPrimitive().isNumber()) {
			return a.getAsDouble() == b.getAsDouble();
		}
		return a.equals(b);
	}

	/** A hand edit of a number: one more, or a tenth less. */
	static JsonPrimitive edited(JsonPrimitive value) {
		double d = value.getAsDouble();
		return d == Math.rint(d) && !value.getAsString().contains(".") ? new JsonPrimitive(value.getAsLong() + 1) : new JsonPrimitive(d * 0.9);
	}

}
