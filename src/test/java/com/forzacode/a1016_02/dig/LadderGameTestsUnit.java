package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.UUID;

import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link LadderGameTests} (no world needed). */
class LadderGameTestsUnit {
	/** The heading is the axis of the last 10 s of movement, else the look snapped to an axis. */
	@Test
	void headingFollowsMovementElseTheLook() {
		List<Vec3> east = List.of(new Vec3(0, 64, 0), new Vec3(1.5, 64, 0.2), new Vec3(4, 64, 0.5));
		assertTrue(TunnelRun.heading(east, LadderRig.NORTH) == Direction.EAST, "moving east, looking north");
		List<Vec3> north = List.of(new Vec3(0, 64, 0), new Vec3(0.3, 64, -3));
		assertTrue(TunnelRun.heading(north, LadderRig.EAST) == Direction.NORTH, "moving north, looking east");
		List<Vec3> still = List.of(new Vec3(0, 64, 0), new Vec3(0.5, 64, 0.5));
		assertTrue(TunnelRun.heading(still, LadderRig.WEST) == Direction.WEST, "barely moving: not the look");
		assertTrue(TunnelRun.heading(List.of(), LadderRig.SOUTH) == Direction.SOUTH, "no samples: not the look");
	}

	/** D-075: a v1.1 dig section (no version) reads as version 1 with the ladder's defaults, keeping what the player changed. */
	@Test
	void anOldDigSectionUpgradesToVersionOne() {
		JsonObject sections = JsonParser.parseString("{\"dig\": {\"networkBlocksPerNight\": 9, \"homeRadius\": 24}}").getAsJsonObject();
		DigConfig old = ModConfig.readSection(sections, "dig", DigConfig.class, DigConfig::new);
		DigConfig defaults = new DigConfig();
		assertTrue(old.version == DigConfig.CURRENT_VERSION && old.networkBlocksPerNight == 9 && old.homeRadius == defaults.homeRadius,
				"the old section: version " + old.version + ", networkBlocksPerNight " + old.networkBlocksPerNight);
		assertTrue(old.ladderMinRun == 16 && old.ladderGapMinutes == 25 && old.ladderStepTicks == 8 && old.ladderSneakStepTicks == 13
				&& old.ladderGlimpseSpotMin == 14 && old.ladderGlimpseSpotMax == 20 && old.ladderLookBackDegrees == 70 && old.ladderUsedRunRadius == 24,
				"the ladder's fields are not their defaults");
		assertFalse(old.upgrade(), "upgraded twice");
		DigConfig fresh = ModConfig.readSection(new JsonObject(), "dig", DigConfig.class, DigConfig::new);
		assertTrue(fresh.version == DigConfig.CURRENT_VERSION && fresh.networkBlocksPerNight == defaults.networkBlocksPerNight, "a fresh section");
	}

	/** The ladder's memory survives a save, and a dig.dat from before v1.2 (no ladder) loads with nobody on the ladder. */
	@Test
	void ladderMemoryRoundTripsAndOldSavesLoad() {
		DigData data = new DigData();
		UUID alex = UUID.randomUUID();
		LadderMemory memory = data.ladder(alex);
		memory.rung = 2;
		memory.lastEvent = 1234;
		memory.lastComing = 1234;
		memory.glimpseDay = 3;
		memory.use(Level.OVERWORLD, new BlockPos(10, -40, 7));
		Tag saved = DigData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		DigData back = DigData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
		LadderMemory loaded = back.ladderOf(alex).orElse(null);
		assertTrue(loaded != null && loaded.rung == 2 && loaded.lastEvent == 1234 && loaded.lastComing == 1234 && loaded.lastGlimpse == Long.MIN_VALUE
				&& loaded.glimpseDay == 3 && loaded.usedRuns.equals(memory.usedRuns), "the ladder did not round-trip");
		CompoundTag old = (CompoundTag) saved;
		old.remove("ladder");
		DigData before = DigData.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
		assertTrue(before.ladderOf(alex).isEmpty(), "an old save has a ladder");
	}
}
