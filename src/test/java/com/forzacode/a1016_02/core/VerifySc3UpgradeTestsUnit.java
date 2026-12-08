package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifySc3UpgradeTests} (no world needed). */
class VerifySc3UpgradeTestsUnit {
	/**
	 * The 1.5.0 file, with hand edits in every section round 3 changed and in two it did not (one key whose default
	 * stayed, and in 16 and 17 also the distance whose default moved): every section reads at this build's version, every
	 * hand edit is kept, and every other value is this build's default (a default changed without a step would leave a
	 * 1.5.0 install on the old number).
	 */
	@Test
	void aConfigWrittenBy150UpgradesAndKeepsHandEdits() throws IOException {
		Path path = FabricLoader.getInstance().getModContainer("a1016_02_gametest").orElseThrow().findPath("review/a1016_02_v15_sc1.json").orElseThrow();
		JsonObject file = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
		JsonObject sections = file.getAsJsonObject("sections");
		Map<String, VerifyScSpoilerTests.Section> all = VerifySc3UpgradeTests.sections();
		assertTrue(sections.size() == 41 && !sections.has("sc32") && !sections.has("sc33"), "the fixture is not 1.5.0's file: " + sections.keySet());
		Map<String, Map<String, JsonElement>> edits = new LinkedHashMap<>();
		for (String name : List.of("sc01", "sc16", "sc17", "sc18", "sc19", "sc20", "entity", "sc25")) {
			JsonObject old = sections.getAsJsonObject(name);
			JsonObject now = VerifySc3UpgradeTests.read(new JsonObject(), name, all.get(name));
			for (Map.Entry<String, JsonElement> e : old.entrySet()) {
				if (!e.getKey().equals("version") && e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()
						&& VerifySc3UpgradeTests.same(e.getValue(), now.get(e.getKey()))) {
					edits.computeIfAbsent(name, n -> new LinkedHashMap<>()).put(e.getKey(), VerifySc3UpgradeTests.edited(e.getValue().getAsJsonPrimitive()));
					break;
				}
			}
		}
		// A distance whose default moved in round 3, changed by hand: a changed value is kept (keepOrNew).
		edits.computeIfAbsent("sc16", n -> new LinkedHashMap<>()).put("b", new JsonPrimitive(600));
		edits.computeIfAbsent("sc17", n -> new LinkedHashMap<>()).put("b", new JsonPrimitive(520));
		edits.forEach((name, keys) -> keys.forEach((key, value) -> sections.getAsJsonObject(name).add(key, value)));
		assertTrue(edits.size() == 8, "not every section got a hand edit: " + edits);

		ModConfig loaded = ModConfig.read(file.toString());
		List<String> wrong = new ArrayList<>();
		if (loaded.configVersion != ModConfig.CONFIG_VERSION) {
			wrong.add("configVersion " + loaded.configVersion);
		}
		for (Map.Entry<String, VerifyScSpoilerTests.Section> e : all.entrySet()) {
			String name = e.getKey();
			JsonObject after = VerifySc3UpgradeTests.read(loaded.sections, name, e.getValue());
			JsonObject defaults = VerifySc3UpgradeTests.read(new JsonObject(), name, e.getValue());
			Map<String, JsonElement> mine = edits.getOrDefault(name, Map.of());
			for (Map.Entry<String, JsonElement> d : defaults.entrySet()) {
				JsonElement expected = mine.getOrDefault(d.getKey(), d.getValue());
				if (!VerifySc3UpgradeTests.same(expected, after.get(d.getKey()))) {
					JsonObject old = sections.has(name) ? sections.getAsJsonObject(name) : new JsonObject();
					wrong.add(name + "." + d.getKey() + " " + after.get(d.getKey()) + " (1.5.0's " + old.get(d.getKey()) + ", expected " + expected + ")");
				}
			}
		}
		assertTrue(wrong.isEmpty(), "a 1.5.0 config read by this build: " + String.join("; ", wrong));
	}
}
