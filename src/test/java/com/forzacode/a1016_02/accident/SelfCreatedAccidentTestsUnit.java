package com.forzacode.a1016_02.accident;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import com.forzacode.a1016_02.accident.sc.Sc15Config;
import com.forzacode.a1016_02.accident.sc.StoodOnData;
import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedAccidentTests} (no world needed). */
class SelfCreatedAccidentTestsUnit {
	/**
	 * The saved days and count round-trip, a world without the file has none; {@code sections.sc15} is version 2, and a
	 * version 1 file's drop of 6 (counted from under the block) becomes 3 from the feet while one of its own is kept.
	 */
	@Test
	void theMemoryRoundTripsAndTheSectionIsVersionTwo() {
		StoodOnData data = new StoodOnData();
		data.record(new UUID(1, 2), 7);
		CompoundTag tag = (CompoundTag) StoodOnData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		StoodOnData back = StoodOnData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(back.count() == 1 && back.lastDay(new UUID(1, 2)) == 7, "not round-tripped");
		assertTrue(StoodOnData.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow().count() == 0, "an empty file loaded a count");
		Sc15Config cfg = ModConfig.readSection(new JsonObject(), Sc15Config.SECTION, Sc15Config.class, Sc15Config::new);
		assertTrue(cfg.version == 3 && cfg.armMinutes == 20 && cfg.minPasses == 3 && cfg.delaySecondsMin == 3 && cfg.delaySecondsMax == 8
				&& cfg.behindMin == 5 && cfg.airDropMax == 3 && cfg.minHealth == 10 && cfg.nobodyWithin == 16 && cfg.maxPerWorld == 6, "the numbers");
		assertTrue(versionOne(6).airDropMax == 3 && versionOne(6).version == 3, "version 1's default drop was kept: " + versionOne(6).airDropMax);
		assertTrue(versionOne(2).airDropMax == 2, "a drop of their own was not kept: " + versionOne(2).airDropMax);
	}

	private static Sc15Config versionOne(int airDropMax) {
		JsonObject section = new JsonObject();
		section.addProperty("version", 1);
		section.addProperty("cavityDepthMax", 6);
		section.addProperty("airDropMax", airDropMax);
		JsonObject sections = new JsonObject();
		sections.add(Sc15Config.SECTION, section);
		return ModConfig.readSection(sections, Sc15Config.SECTION, Sc15Config.class, Sc15Config::new);
	}
}
