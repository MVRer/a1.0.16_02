package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.testing.Sweep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Pilot for the unit layer: one pure property, one test on the registries. Removed once real tests move here. */
class PilotUnitTests {
	@Test
	void rollIsAFunctionOfSeedAndSalt() {
		Sweep.longs(16, 2000, seed -> assertEquals(WorldProfile.roll(seed, seed * 31 + 7), WorldProfile.roll(seed, seed * 31 + 7)));
	}

	@Test
	void placedBlockRoundTripsWithRegistries() {
		var ops = Mc.nbtOps();
		var placed = new PlacedBlock(GlobalPos.of(Level.NETHER, new BlockPos(7, 7, 7)), Blocks.CRAFTING_TABLE.defaultBlockState());
		Tag tag = PlacedBlock.CODEC.encodeStart(ops, placed).getOrThrow();
		assertEquals(placed, PlacedBlock.CODEC.parse(ops, tag).getOrThrow());
		assertTrue(Mc.registries().lookup(net.minecraft.core.registries.Registries.BIOME).isPresent());
	}
}
