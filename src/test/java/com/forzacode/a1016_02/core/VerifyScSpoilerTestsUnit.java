package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifyScSpoilerTests} (no world needed). */
class VerifyScSpoilerTestsUnit {
	@Test
	void noConfigFieldNamesTheThing() throws IOException {
		Gson gson = new Gson();
		List<String> named = new ArrayList<>();
		for (Map.Entry<String, VerifyScSpoilerTests.Section> entry : VerifyScSpoilerTests.sections().entrySet()) {
			JsonObject written = gson.toJsonTree(VerifyScSpoilerTests.read(new JsonObject(), entry.getKey(), entry.getValue())).getAsJsonObject();
			for (String key : written.keySet()) {
				String why = VerifyScSpoilerTests.keyRefusal(key);
				if (why != null) {
					named.add(entry.getKey() + "." + key + " (" + why + ")");
				}
			}
		}
		// The file this server wrote, once every section of the layer was read (as the game reads it: each is written back
		// then, so a file left by an older build holds the new keys too).
		for (Map.Entry<String, VerifyScSpoilerTests.Section> entry : VerifyScSpoilerTests.sections().entrySet()) {
			VerifyScSpoilerTests.section(entry.getKey(), entry.getValue());
		}
		Path file = FabricLoader.getInstance().getConfigDir().resolve("a1016_02.json");
		if (Files.isRegularFile(file)) {
			JsonElement root = JsonParser.parseString(Files.readString(file));
			JsonObject sections = root.isJsonObject() && root.getAsJsonObject().get("sections") instanceof JsonObject s ? s : new JsonObject();
			for (String name : sections.keySet()) {
				if (!name.equals("sc") && !name.matches("sc\\d\\d")) {
					continue;
				}
				assertTrue(VerifyScSpoilerTests.sections().containsKey(name), "the section " + name + " is not held to D-080 here (a second-wave section's class is ScNNConfig"
						+ " in its sc2 package; a first-wave one is listed in sections())");
				if (sections.get(name) instanceof JsonObject section) {
					for (String key : section.keySet()) {
						String why = VerifyScSpoilerTests.keyRefusal(key);
						if (why != null) {
							named.add(file.getFileName() + ": " + name + "." + key + " (" + why + ")");
						}
					}
				}
			}
		}
		assertTrue(named.isEmpty(), named.size() + " config keys name the thing (D-080): " + named);
	}

	/**
	 * A dev config from before the keys were opaque keeps every hand edit: each old key's value (changed from its default)
	 * is read into its field, the section is at its version, and only the new keys are written back (none of the old).
	 */
	@Test
	void everyOldKeyIsCarriedToItsNewKey() throws ReflectiveOperationException {
		Gson gson = new Gson();
		List<String> wrong = new ArrayList<>();
		for (Map.Entry<String, VerifyScSpoilerTests.Section> entry : VerifyScSpoilerTests.sections().entrySet()) {
			VerifyScSpoilerTests.Section s = entry.getValue();
			if (s.opaqueFrom() == 0) {
				continue;
			}
			Object defaults = s.fresh().get();
			JsonObject old = new JsonObject();
			old.addProperty("version", s.opaqueFrom() - 1);
			Map<Field, Object> edited = new LinkedHashMap<>();
			List<Field> newer = new ArrayList<>();
			for (Field field : s.type().getFields()) {
				SerializedName named = field.getAnnotation(SerializedName.class);
				if (Modifier.isStatic(field.getModifiers()) || field.getName().equals("version")) {
					continue;
				}
				if (s.newer().contains(field.getName())) {
					// Added after the keys were made opaque: no key from before, and an old file reads it at its default.
					if (named == null || named.alternate().length != 0) {
						wrong.add(entry.getKey() + "." + field.getName() + " is newer than its opaque step but has " + (named == null ? "no letter" : "an old key"));
					} else {
						newer.add(field);
					}
					continue;
				}
				if (named == null || named.alternate().length == 0) {
					wrong.add(entry.getKey() + "." + field.getName() + " has no key from before");
					continue;
				}
				Object value = VerifyScSpoilerTests.edit(field.get(defaults));
				edited.put(field, value);
				old.add(named.alternate()[0], gson.toJsonTree(value));
			}
			if (newer.size() != s.newer().size()) {
				wrong.add(entry.getKey() + ": newer fields " + s.newer() + ", found " + newer.stream().map(Field::getName).toList());
			}
			JsonObject file = new JsonObject();
			file.add(entry.getKey(), old);
			Object read = VerifyScSpoilerTests.read(file, entry.getKey(), s);
			if (s.type().getField("version").getInt(read) != s.current()) {
				wrong.add(entry.getKey() + " at version " + s.type().getField("version").getInt(read) + ", not " + s.current());
			}
			JsonObject writtenNewer = gson.toJsonTree(read).getAsJsonObject();
			for (Field field : newer) {
				if (!VerifyScSpoilerTests.same(field.get(read), field.get(defaults))) {
					wrong.add(entry.getKey() + "." + field.getName() + " " + gson.toJson(field.get(read)) + " from a file without it, not its default");
				}
				if (!writtenNewer.has(field.getAnnotation(SerializedName.class).value())) {
					wrong.add(entry.getKey() + " wrote " + writtenNewer.keySet() + " without " + field.getName());
				}
			}
			for (Map.Entry<Field, Object> e : edited.entrySet()) {
				Object now = e.getKey().get(read);
				if (!VerifyScSpoilerTests.same(now, e.getValue())) {
					wrong.add(entry.getKey() + "." + e.getKey().getName() + " " + gson.toJson(now) + ", the hand edit was " + gson.toJson(e.getValue()));
				}
			}
			JsonObject written = gson.toJsonTree(read).getAsJsonObject();
			for (Field field : edited.keySet()) {
				SerializedName named = field.getAnnotation(SerializedName.class);
				if (written.has(named.alternate()[0]) || !written.has(named.value())) {
					wrong.add(entry.getKey() + " wrote " + written.keySet() + " for " + field.getName());
				}
			}
			// Read again (a file already upgraded): the same values.
			JsonObject again = new JsonObject();
			again.add(entry.getKey(), written);
			Object twice = VerifyScSpoilerTests.read(again, entry.getKey(), s);
			for (Map.Entry<Field, Object> e : edited.entrySet()) {
				if (!VerifyScSpoilerTests.same(e.getKey().get(twice), e.getValue())) {
					wrong.add(entry.getKey() + "." + e.getKey().getName() + " lost on the second read");
				}
			}
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong);
	}

	/**
	 * SC2-0a: the second wave's words are held in every form the checks read (a log line's words, a literal's letters, a
	 * key's camelCase parts, plurals and -ed), Iris's "shader pack" is not a word of the layer, and a dropped generic
	 * word is not held; an sc2 section is found by itself (none exists before the wave's features).
	 */
	@Test
	void theSecondWavesWordsAreHeld() {
		assertTrue("pyramid".equals(VerifyScSpoilerTests.namedIn("[a1016] {}: the pyramid at {}", false)), "a log line's word");
		assertTrue("wolves".equals(VerifyScSpoilerTests.namedIn("[a1016] calmed 3 wolves", false)), "a plural listed as itself");
		assertTrue("hunt".equals(VerifyScSpoilerTests.namedIn("[a1016] hunted for 40 s", false)), "a word with -ed");
		assertTrue("ring".equals(VerifyScSpoilerTests.namedIn("noring", true)) && "apex".equals(VerifyScSpoilerTests.namedIn("toapex", true)), "a word inside a literal");
		assertTrue("hunt".equals(VerifyScSpoilerTests.namedWord("huntSecondsMax")) && "follower".equals(VerifyScSpoilerTests.namedWord("followerDays")), "a key's part");
		assertTrue("map".equals(VerifyScSpoilerTests.namedIn("[a1016] the map changed", false)) && "book".equals(VerifyScSpoilerTests.namedIn("[a1016] 2 books moved", false)), "a generic word");
		assertTrue(VerifyScSpoilerTests.namedIn("[a1016] Iris is loaded; a shader pack counts as in use", false) == null, "Iris's shader pack counted as a word of the layer");
		assertTrue(VerifyScSpoilerTests.namedIn("[a1016] could not read the file", false) == null && VerifyScSpoilerTests.SC2_DROPPED.contains("file"), "a dropped word is held");
		for (List<String> list : List.of(VerifyScSpoilerTests.SC2, VerifyScSpoilerTests.SC2_GENERIC)) {
			for (String word : list) {
				assertTrue(word.equals(VerifyScSpoilerTests.namedIn("[a1016] " + word, false)), "'" + word + "' is not held");
			}
		}
		for (Map.Entry<String, VerifyScSpoilerTests.Section> entry : VerifyScSpoilerTests.secondWave().entrySet()) {
			assertTrue(entry.getKey().matches("sc\\d\\d") && entry.getValue().opaqueFrom() == 0, "an sc2 section: " + entry.getKey());
		}
	}

	/**
	 * R3-S: round 3's words are held in every form the checks read, as the second wave's are; a word watched by hand is
	 * not held. The config, commands and log checks above read them through {@link #LISTS}.
	 */
	@Test
	void theThirdRoundsWordsAreHeld() {
		assertTrue("crumb".equals(VerifyScSpoilerTests.namedIn("[a1016] {}: 3 crumbs at {}", false)), "a plural");
		assertTrue("glitch".equals(VerifyScSpoilerTests.namedIn("[a1016] glitched", false)) && "awake".equals(VerifyScSpoilerTests.namedIn("[a1016] awaked", false)), "a word with -ed");
		assertTrue(VerifyScSpoilerTests.namedIn("lostbreadcrumb", true) != null && "summit".equals(VerifyScSpoilerTests.namedIn("nosummit", true)), "a word inside a literal");
		assertTrue("fault".equals(VerifyScSpoilerTests.namedWord("faultEdge")) && "edition".equals(VerifyScSpoilerTests.namedWord("editionsMax")), "a key's part");
		for (List<String> list : List.of(VerifyScSpoilerTests.SC3, VerifyScSpoilerTests.SC3_GENERIC)) {
			for (String word : list) {
				assertTrue(word.equals(VerifyScSpoilerTests.namedIn("[a1016] " + word, false)), "'" + word + "' is not held");
			}
		}
		for (String word : VerifyScSpoilerTests.SC3_WATCHED) {
			assertTrue(VerifyScSpoilerTests.namedIn("[a1016] " + word, false) == null, "a watched word is held: " + word);
		}
	}

	/**
	 * The SC-7 row's spoiler grep on the log: no INFO, WARN or ERROR line of the layer names a feature. The layer's lines
	 * are those in its {@code sc} packages and in its files outside them ({@link #LAYER_FILES}), and any line anywhere whose
	 * strings name an {@code sc} id; each call's format and every string in it are held to the list, word by word.
	 */
	@Test
	void noLogLineOfTheLayerNamesAFeature() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found from " + Paths.get("").toAbsolutePath());
		List<String> named = new ArrayList<>();
		int lines = 0;
		try (Stream<Path> files = Files.walk(sources)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String rel = sources.relativize(file).toString().replace('\\', '/');
				boolean layer = rel.contains("/sc/") || rel.contains("/sc2/") || VerifyScSpoilerTests.LAYER_FILES.contains(rel);
				String text = Files.readString(file);
				Matcher call = VerifyScSpoilerTests.LOG_CALL.matcher(text);
				while (call.find()) {
					List<String> strings = VerifyScSpoilerTests.strings(text, call.end());
					if (!layer && strings.stream().noneMatch(s -> VerifyScSpoilerTests.SC_ID.matcher(s).find())) {
						continue;
					}
					lines++;
					for (String s : strings) {
						String word = VerifyScSpoilerTests.namedInLog(s);
						if (word != null) {
							int line = (int) text.substring(0, call.start()).chars().filter(c -> c == '\n').count() + 1;
							named.add(rel + ":" + line + " \"" + s + "\" ('" + word + "')");
						}
					}
				}
			}
		}
		assertTrue(lines >= 30, "only " + lines + " log lines of the layer were found in " + sources);
		assertTrue(named.isEmpty(), named.size() + " log lines of the layer name a feature (D-080): " + named);
	}

	/**
	 * R13-6: no INFO, WARN or ERROR line of the second wave gives a position (a stack moved between two bases, a spot in
	 * the rock: the evidence that it was the mod); where is at DEBUG. The dev-only galleries aside.
	 */
	@Test
	void noLogLineOfTheSecondWaveGivesAPosition() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found from " + Paths.get("").toAbsolutePath());
		List<String> placed = new ArrayList<>();
		int lines = 0;
		try (Stream<Path> files = Files.walk(sources)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String rel = sources.relativize(file).toString().replace('\\', '/');
				if (!rel.contains("/sc2/") || rel.contains("Gallery")) {
					continue;
				}
				String text = Files.readString(file);
				Matcher call = VerifyScSpoilerTests.LOG_CALL.matcher(text);
				while (call.find()) {
					lines++;
					String args = VerifyScSpoilerTests.arguments(text, call.end());
					if (args.contains("toShortString") || args.contains("getX()") || args.contains("blockPosition()")) {
						int line = (int) text.substring(0, call.start()).chars().filter(c -> c == '\n').count() + 1;
						placed.add(rel + ":" + line);
					}
				}
			}
		}
		assertTrue(lines >= 10, "only " + lines + " log lines of the second wave were found in " + sources);
		assertTrue(placed.isEmpty(), placed.size() + " log lines of the second wave give a position at INFO or above: " + placed);
	}

	/**
	 * R13-5: no WARN or ERROR line of the layer hands its throwable to the logger, whose frames would print the layer's class
	 * names into latest.log: the layer's go through {@code ScLog} (its line, the exception's neutral name; the trace at
	 * DEBUG). The layer's lines as {@link #noLogLineOfTheLayerNamesAFeature} finds them; {@link #THROWN_PENDING} aside.
	 */
	@Test
	void noWarnOrErrorOfTheLayerHandsItsThrowableToTheLogger() throws IOException {
		assertTrue(VerifyScSpoilerTests.thrownLast("A1016_02.LOGGER.error(\"[a1016] s2: {} failed\", kind, e);", 0) && !VerifyScSpoilerTests.thrownLast("LOGGER.warn(\"[a1016] x {}\", e.toString());", 0)
				&& VerifyScSpoilerTests.thrownLast("LOGGER.error(\"[a1016] x\", new IllegalStateException(\"y\"));", 0), "the rule's own check");
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		List<String> found = new ArrayList<>();
		int calls = 0;
		try (Stream<Path> files = Files.walk(sources)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String rel = sources.relativize(file).toString().replace('\\', '/');
				boolean layer = rel.contains("/sc/") || rel.contains("/sc2/") || VerifyScSpoilerTests.LAYER_FILES.contains(rel);
				String text = Files.readString(file);
				Matcher call = VerifyScSpoilerTests.LOGGER_WARN.matcher(text);
				while (call.find()) {
					List<String> strings = VerifyScSpoilerTests.strings(text, call.end());
					if (!layer && strings.stream().noneMatch(s -> VerifyScSpoilerTests.SC_ID.matcher(s).find())) {
						continue;
					}
					calls++;
					if (VerifyScSpoilerTests.thrownLast(text, call.start()) && !VerifyScSpoilerTests.THROWN_PENDING.contains(rel)) {
						int line = (int) text.substring(0, call.start()).chars().filter(c -> c == '\n').count() + 1;
						found.add(rel + ":" + line);
					}
				}
			}
		}
		assertTrue(calls >= 5, "only " + calls + " WARN and ERROR lines of the layer were found");
		assertTrue(found.isEmpty(), found.size() + " WARN or ERROR lines of the layer hand their throwable to the logger (use ScLog): " + found);
	}
}
