package com.forzacode.a1016_02.accident;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link CrossGameTests} (no world needed). */
class CrossGameTestsUnit {
	@Test
	void latinCrossCells() {
		BlockPos b = new BlockPos(40, 64, -20);
		// 5 tall: the post y0 to y4, the arms on y3 (one block of post above them, three below).
		List<BlockPos> five = List.of(b, b.above(1), b.above(2), b.above(3), b.above(4), b.above(3).east(), b.above(3).west());
		// 6 tall: the post y0 to y5, the arms on y4 (one block above them, four below).
		List<BlockPos> six = List.of(b, b.above(1), b.above(2), b.above(3), b.above(4), b.above(5), b.above(4).east(), b.above(4).west());
		List<BlockPos> sixAlongZ = List.of(b, b.above(1), b.above(2), b.above(3), b.above(4), b.above(5), b.above(4).south(), b.above(4).north());
		assertTrue(CrossBuilder.cells(b, 5, Direction.Axis.X).equals(five), "5 tall: " + CrossBuilder.cells(b, 5, Direction.Axis.X));
		assertTrue(CrossBuilder.cells(b, 6, Direction.Axis.X).equals(six), "6 tall: " + CrossBuilder.cells(b, 6, Direction.Axis.X));
		assertTrue(CrossBuilder.cells(b, 6, Direction.Axis.Z).equals(sixAlongZ), "6 tall along z: " + CrossBuilder.cells(b, 6, Direction.Axis.Z));
		// New crosses are 5 or 6 tall, and a saved config with the old 3 to 4 cannot make a plus sign.
		RandomSource random = RandomSource.create(1016);
		Set<Integer> heights = new HashSet<>();
		for (int i = 0; i < 64; i++) {
			heights.add(CrossBuilder.height(random, new AccidentConfig()));
		}
		assertTrue(heights.equals(Set.of(5, 6)), "default heights " + heights);
		AccidentConfig stale = new AccidentConfig();
		stale.latinCrossMinHeight = 3;
		stale.latinCrossMaxHeight = 4;
		for (int i = 0; i < 16; i++) {
			int height = CrossBuilder.height(random, stale);
			assertTrue(height == CrossBuilder.MIN_HEIGHT, "a " + height + " tall cross from a config of 3 to 4");
		}
	}
}
