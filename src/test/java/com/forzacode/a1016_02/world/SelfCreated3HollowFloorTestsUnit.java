package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.forzacode.a1016_02.world.sc2.kit.Heights;
import com.forzacode.a1016_02.world.sc2.kit.Overlay;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.LineShape;
import com.forzacode.a1016_02.world.sc2.s19.Sc19Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3HollowFloorTests} (the real noise only, no world needed). */
class SelfCreated3HollowFloorTestsUnit {
	/**
	 * The hollow's land top read a volume at a time ({@code HollowLand}) is the generator's own top
	 * ({@code Terrain.ground}, a column at a time) at every point, in mountains and hills of three real worlds (six areas of
	 * each), clamped the same way under its lowest height; and it is cheaper. The noise is the default overworld's at its
	 * height, as {@code Sc2RealNoise.normal} makes it (SelfCreated2HollowTestsUnit.realTerrain); the game test of the same
	 * name checks one area of it in a real level.
	 */
	@Test
	void theHollowsLandReadAVolumeAtATimeIsTheColumnsOwnTop() {
		SelfCreated3HollowFloorTests.LandRead read = SelfCreated3HollowFloorTests.readLand(SelfCreated2HollowTestsUnit::realTerrain,
				SelfCreated3HollowFloorTests.LAND_SEEDS, 6);
		System.out.println(String.format(Locale.ROOT, "[a1016] sc2h hollow land: %d points, %d differ, volume %.1f us a point, columns %.1f us", read.points(),
				read.differ(), read.fast() / 1e3 / read.points(), read.slow() / 1e3 / read.points()));
		assertTrue(read.wrong().isEmpty(), read.wrong().isEmpty() ? "" : read.wrong().getFirst());
		assertTrue(read.points() == 3024, "points " + read.points());
		assertTrue(read.differ() == 0, "the volume's top is the column's: " + read.differ() + " of " + read.points() + " differ, first " + read.first());
	}

	/**
	 * R12-2 (FIX-R3-B), moved from the game test of the same name (which keeps the hollow's pin, over a real level's
	 * registries, and the {@code -Da1016_02.sc3pin3} printing of the pins): the hollow's and the floor's version 3 starts
	 * ({@link SelfCreated3HollowFloorTests#PINS3}) and the line's version 3 (its first segment, {@link
	 * SelfCreated3HollowFloorTests#PIN3_LINE}) still build cell for cell as before over SC2-H's world's noise, their fill
	 * hashed as the kit's pins are.
	 */
	@Test
	void version3OfTheHollowAndTheFloorStillBuildsAsBefore() {
		Sc2RealNoise.World world = SelfCreated2HollowTestsUnit.realWorld(SelfCreated2HeightsTests.REAL_SEED);
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		List<String> wrong = new ArrayList<>();
		for (String id : List.of("s18", "s20")) {
			Sc2Kind kind = Sc2Kind.get(id);
			long[] p = SelfCreated3HollowFloorTests.PINS3.get(id);
			Start start = new Start(BlockPos.of(p[0]), Direction.from2DDataValue((int) p[1]), (int) p[2], p[3], (int) p[4]);
			long hash = fillHash(registries, world, kind.shape(start, world.terrain()));
			if (hash != p[5]) {
				wrong.add(id + " v" + p[4] + " fills to " + hash + ", pinned " + p[5]);
			}
		}
		Snapshot snapshot = Sc2RealNoise.snapshot(world.seed());
		// The pinned segment is laid out with round 3's line numbers (round 4 moved the line out; the pin is of the shape).
		LinePlan.Segment segment = LinePlan.of(snapshot.seed(), snapshot.salt(), SelfCreated4FindTests.r3Line(), world.minY(), world.maxY()).getFirst();
		long line = fillHash(registries, world, new LineShape(segment, world.terrain(), 3));
		if (line != SelfCreated3HollowFloorTests.PIN3_LINE) {
			wrong.add("s19 v3 fills to " + line + ", pinned " + SelfCreated3HollowFloorTests.PIN3_LINE);
		}
		assertTrue(wrong.isEmpty(), "pinned versions changed: " + wrong);
	}

	/**
	 * {@code SelfCreated3KitTests.fillHash(level, world, shape)} with the registries given (it reads only the level's
	 * registries; the kinds hashed here ask none of them): the shape filled into an overlay over its window of the noise
	 * ({@code SelfCreated3KitTests.base}), every cell's key and state hashed in key order.
	 */
	static long fillHash(RegistryAccess registries, Sc2RealNoise.World world, Shape shape) {
		int lowest = Heights.lowest(world.height(), world.generator());
		Overlay overlay = new Overlay(SelfCreated3KitTests.base(world, shape), true);
		overlay.fill(shape, world.terrain(), registries, lowest, world.maxY(), Optional.empty());
		long[] keys = overlay.cells().keySet().toLongArray();
		java.util.Arrays.sort(keys);
		long hash = 1125899906842597L;
		for (long key : keys) {
			BlockState state = overlay.cells().get(key);
			hash = hash * 31 + key;
			hash = hash * 31 + state.toString().hashCode();
		}
		return hash;
	}
}
