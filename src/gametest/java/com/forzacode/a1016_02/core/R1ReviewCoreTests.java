package com.forzacode.a1016_02.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.forzacode.a1016_02.accident.AccidentConfig;
import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.dig.DigConfig;
import com.forzacode.a1016_02.director.CardInfo;
import com.forzacode.a1016_02.director.DirectorBrain;
import com.forzacode.a1016_02.director.DirectorConfig;
import com.forzacode.a1016_02.ending.EndingConfig;
import com.forzacode.a1016_02.ending.d.EndingDConfig;
import com.forzacode.a1016_02.entity.EntityConfig;
import com.forzacode.a1016_02.lore.LoreConfig;
import com.forzacode.a1016_02.world.WorldConfig;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Bug hunt R1 (v1.2): config versioning (D-075) against Mariano's real v1.1 file and hand edits. Pure: nothing here
 * reads or writes the live config file. {@link ConfigVersionTests} extends this.
 */
public class R1ReviewCoreTests {
	private static final Gson GSON = new Gson();

	/** Mariano's real v1.1 {@code config/a1016_02.json} (copied read only into the test resources). */
	static String realV11File() {
		Path path = FabricLoader.getInstance().getModContainer("a1016_02_gametest").orElseThrow().findPath("review/a1016_02_v11.json").orElseThrow();
		try {
			return Files.readString(path, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	record Section(Class<?> type, Supplier<?> defaults, Set<String> stepped) {
	}

	static Map<String, Section> sections() {
		Map<String, Section> map = new LinkedHashMap<>();
		map.put("director", new Section(DirectorConfig.class, DirectorConfig::new,
				Set.of("version", "aloneAmbientPerHour", "proximityAmbientPerHour", "tracesMinorsPerHour", "stageTagWeights")));
		map.put("atmosphere", new Section(AtmosphereConfig.class, AtmosphereConfig::new, Set.of("version", "caveSoundAloneRadius", "fogDriftFadeTicks")));
		map.put("entity", new Section(EntityConfig.class, EntityConfig::new, Set.of("version")));
		map.put("dig", new Section(DigConfig.class, DigConfig::new, Set.of("version")));
		map.put("world", new Section(WorldConfig.class, WorldConfig::new, Set.of()));
		map.put("accident", new Section(AccidentConfig.class, AccidentConfig::new, Set.of()));
		map.put("ending", new Section(EndingConfig.class, EndingConfig::new, Set.of()));
		map.put("ending_d", new Section(EndingDConfig.class, EndingDConfig::new, Set.of()));
		map.put("lore", new Section(LoreConfig.class, LoreConfig::new, Set.of()));
		return map;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static Object read(JsonObject sections, String name, Section s) {
		return ModConfig.readSection(sections, name, (Class) s.type(), (Supplier) s.defaults());
	}

	/** As written to the file and read back (floats compare as their text, as in the file). */
	static JsonObject tree(Object value) {
		return JsonParser.parseString(GSON.toJson(value)).getAsJsonObject();
	}

	static final Set<String> PACING_STEP = Set.of("tracesStartMinHours", "tracesStartMaxHours", "proximityStartMinHours",
			"proximityStartMaxHours", "tempoShift", "aloneMaxAmbient", "tracesAmbientPerHour", "proximityMinorsPerHourMin", "proximityMinorsPerHourMax",
			"proximityMajorEveryHoursMin", "proximityMajorEveryHoursMax", "firstAccidentMinHours", "emptySessionChance", "pityStartHours",
			"fogDriftMinSeconds", "fogDriftMaxSeconds");

	/** A bare env for {@link DirectorBrain#advanceWorld}: Alone, neutral attention. */
	static final class Env implements DirectorBrain.Env {
		Stage stage = Stage.ALONE;

		@Override
		public Stage stage() {
			return stage;
		}

		@Override
		public void setStage(Stage stage) {
			this.stage = stage;
		}

		@Override
		public double attention() {
			return 10;
		}

		@Override
		public double tension() {
			return 0;
		}

		@Override
		public void addTension(double delta, String reason) {
		}

		@Override
		public boolean contextFits(CardInfo card) {
			return true;
		}

		@Override
		public FireResult fire(CardInfo card, boolean fake) {
			return FireResult.FIRED;
		}
	}
}
