package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.UUID;

import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.dig.sc.DigScMemory;
import com.forzacode.a1016_02.dig.sc.Sc12Config;
import com.forzacode.a1016_02.dig.sc.Sc13Config;
import com.forzacode.a1016_02.dig.sc.WayBack;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedDigTests} (no world needed). */
class SelfCreatedDigTestsUnit {
	/** dig.dat keeps the layer's part only when there is one, and an old file loads with none; the sections are version 2. */
	@Test
	void theLayersPartOfDigDataRoundTripsAndOldFilesLoadWithNone() {
		DigData data = new DigData();
		CompoundTag empty = DigData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow() instanceof CompoundTag t ? t : null;
		assertFalse(empty.contains("sc"), "an empty part was written");
		data.sc().setRestArm(new UUID(3, 4), new DigScMemory.RestArm(net.minecraft.core.GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 2, 3)), 77_000, true));
		data.sc().countRestRefusal();
		data.sc().countWayBack();
		CompoundTag tag = (CompoundTag) DigData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow();
		DigData back = DigData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(back.sc().restArms().equals(data.sc().restArms()) && back.sc().restRefusals() == 1 && back.sc().wayBacks() == 1,
				"the part did not round-trip: " + back.sc().restArms());
		DigData old = DigData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, new CompoundTag()).getOrThrow();
		assertTrue(old.sc().isEmpty(), "an old file loaded a part");
		Sc12Config sc12 = ModConfig.readSection(new JsonObject(), Sc12Config.SECTION, Sc12Config.class, Sc12Config::new);
		Sc13Config sc13 = ModConfig.readSection(new JsonObject(), Sc13Config.SECTION, Sc13Config.class, Sc13Config::new);
		assertTrue(sc12.version == 2 && sc12.shaftBelowMax == 2 && sc12.armNights == 3 && sc12.sharedBedRadius == 8 && sc12.sharedSeconds == 20
				&& sc12.maxPerWorld == 3, "sc12's numbers");
		assertTrue(sc13.version == 2 && sc13.pastBlocks == 40 && sc13.trailSampleTicks == 20 && sc13.trailLength == 96 && sc13.nextTorchWithin == 6
				&& sc13.nobodyWithin == 16 && sc13.maxPerWorld == 1, "sc13's numbers");
	}

	/** The trail keeps a sample per block moved, starts again after a jump or in another dimension, and keeps at most its length. */
	@Test
	void theTrailKeepsMovesAndStartsAgainAfterAJump() {
		UUID player = UUID.randomUUID();
		Sc13Config config = new Sc13Config();
		try {
			WayBack.add(player, Level.OVERWORLD, new BlockPos(0, 10, 0), 0, config);
			WayBack.add(player, Level.OVERWORLD, new BlockPos(0, 10, 0), 20, config);
			WayBack.add(player, Level.OVERWORLD, new BlockPos(3, 10, 0), 40, config);
			assertTrue(WayBack.trail(player, Level.OVERWORLD).size() == 2, "standing still added samples");
			WayBack.add(player, Level.OVERWORLD, new BlockPos(30, 10, 0), 60, config);
			assertTrue(WayBack.trail(player, Level.OVERWORLD).size() == 1, "a jump of 27 blocks kept the trail");
			WayBack.add(player, Level.NETHER, new BlockPos(31, 10, 0), 80, config);
			assertTrue(WayBack.trail(player, Level.OVERWORLD).isEmpty() && WayBack.trail(player, Level.NETHER).size() == 1, "another dimension kept it");
			for (int i = 0; i < 200; i++) {
				WayBack.add(player, Level.NETHER, new BlockPos(31 + i, 10, 0), 100 + i, config);
			}
			assertTrue(WayBack.trail(player, Level.NETHER).size() == config.trailLength, "kept " + WayBack.trail(player, Level.NETHER).size());
		} finally {
			WayBack.forget(player);
		}
	}
}
