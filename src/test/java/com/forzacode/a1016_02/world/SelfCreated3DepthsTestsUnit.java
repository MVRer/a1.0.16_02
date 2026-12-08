package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreated3DepthsTests.*;

import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Heights;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.s16.PyramidShape;
import com.forzacode.a1016_02.world.sc2.s16.deep.Depths;
import com.forzacode.a1016_02.world.sc2.s16.deep.DepthsPlan.House;
import com.forzacode.a1016_02.world.sc2.s16.deep.DepthsPlan.Level;
import com.forzacode.a1016_02.world.sc2.s16.deep.DepthsPlan.Stair;
import com.forzacode.a1016_02.world.sc2.s16.deep.DepthsPlan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3DepthsTests} (no world needed). */
class SelfCreated3DepthsTestsUnit {
	/**
	 * Version 5 on land (open and sealed) has depths with four levels over deep land, every size; version 4 and 3 starts
	 * have none (their tunnel's end face sealed as before, R12-2), nor the sea form; the pyramid's box encloses the depths'
	 * and every cell of them stands inside the footprint less 3 and over the height margin.
	 */
	@Test
	void version5HasDepthsAndOlderOnesKeepTheirDeadEnd() {
		HolderLookup.Provider registries = Mc.registries();
		List<String> wrong = new ArrayList<>();
		for (int size = 0; size < 4; size++) {
			for (boolean sealed : new boolean[] {false, true}) {
				PyramidShape shape = shape(registries, size, sealed, 0x3300L + size, Direction.EAST, 140, -64, PyramidShape.VERSION);
				Depths depths = shape.depths();
				if (!depths.present() || depths.plan().levels().size() != 4) {
					wrong.add(size + (sealed ? " sealed" : "") + ": " + (depths.present() ? depths.plan().levels() : "none"));
					continue;
				}
				BoundingBox box = shape.box();
				BoundingBox deep = depths.box().orElseThrow();
				if (!box.isInside(deep.minX(), deep.minY(), deep.minZ()) || !box.isInside(deep.maxX(), deep.maxY(), deep.maxZ())) {
					wrong.add(size + ": the box " + box + " does not hold " + deep);
				}
				int limit = shape.halfWidth() - DepthsPlan.FOOTPRINT_IN;
				for (BlockPos cell : extents(shape).keySet()) {
					int s = depths.plan().s(cell.getX(), cell.getZ());
					int f = depths.plan().f(cell.getX(), cell.getZ());
					if (Math.max(Math.abs(s), Math.abs(f)) > limit) {
						wrong.add(size + ": " + cell.toShortString() + " outside the footprint less 3");
						break;
					}
				}
			}
			for (int version = 3; version <= 4; version++) {
				PyramidShape old = shape(registries, size, false, 0x3300L + size, Direction.EAST, 140, -64, version);
				if (old.depths().present() || old.depths() != Depths.NONE) {
					wrong.add(size + " v" + version + " has depths");
				}
			}
		}
		PyramidShape sea = new PyramidShape(new Start(new BlockPos(0, 40, 0), Direction.EAST, PyramidShape.variant(1, false, true, true), 7L, PyramidShape.VERSION),
				flat(registries, 40, 70));
		if (sea.depths().present()) {
			wrong.add("the sea form has depths");
		}
		assertTrue(wrong.isEmpty(), "the depths by version: " + wrong);
	}

	/**
	 * At least 3 of rock between any two parts (the levels with their walls, the stairs, the pit's lining and its tunnel)
	 * but where they join, every size, both turns, every facing; with the rooms and without.
	 */
	@Test
	void everyPartKeepsThreeOfRockButWhereItJoins() {
		HolderLookup.Provider registries = Mc.registries();
		List<String> wrong = new ArrayList<>();
		for (int size = 0; size < 4; size++) {
			for (long seed = 0; seed < 2; seed++) {
				for (Direction facing : new Direction[] {Direction.EAST, Direction.NORTH}) {
					for (boolean rooms : new boolean[] {true, false}) {
						int sz = size;
						long sd = 0x33A0L + seed * 7;
						PyramidShape shape = rooms ? shape(registries, sz, false, sd, facing, 140, -64, PyramidShape.VERSION)
								: Depths.withoutRooms(() -> shape(registries, sz, false, sd, facing, 140, -64, PyramidShape.VERSION));
						String why = gaps(shape);
						if (why != null) {
							wrong.add(size + " " + facing + " m" + shape.depths().plan().mirror() + (rooms ? "" : " no rooms") + ": " + why);
						}
					}
				}
			}
		}
		assertTrue(wrong.isEmpty(), "rock between the parts: " + wrong);
	}

	/**
	 * Fit: the deep dark at the rooms' feet drops the rooms (the stair then goes down 16 to the warren); at the warren's,
	 * all of it; so does a world too short for the end, or land too near over a level; a pyramid with none has its version
	 * 4 box. The depths are inside the pyramid (its interior holds every level, a stair and his tunnel; a wall does not), a
	 * stair counts as the level it leaves.
	 */
	@Test
	void theLevelsAreDroppedInOrderAndAreInside() {
		HolderLookup.Provider registries = Mc.registries();
		List<String> wrong = new ArrayList<>();
		Holder<Biome> plains = registries.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);
		Holder<Biome> dark = registries.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.DEEP_DARK);
		BlockPos origin = new BlockPos(16 * 2000 + 8, 141, 16 * 2000 + 8);
		int size = 1;
		int p = 141 - (PyramidShape.halfWidth(size) - PyramidShape.SHELL - PyramidShape.RIM);
		for (int lvl = 1; lvl <= 4; lvl++) {
			int darkY = p - (lvl - 1) * DepthsPlan.DROP;
			Terrain t = biomeByHeight(registries, 140, y -> y == darkY ? dark : plains, -64);
			PyramidShape s = new PyramidShape(new Start(origin, Direction.EAST, PyramidShape.variant(size, false, false, false, 1), 0x33C2L, PyramidShape.VERSION), t);
			int levels = s.depths().present() ? s.depths().plan().levels().size() : 0;
			int want = lvl == 2 ? 3 : 0;
			if (levels != want) {
				wrong.add("deep dark at L" + lvl + ": " + levels + " levels, wanted " + want);
			}
		}
		PyramidShape v4 = new PyramidShape(new Start(origin, Direction.EAST, PyramidShape.variant(size, false, false, false, 1), 0x33C2L, 4), flat(registries, 140,
				Integer.MIN_VALUE));
		// A world whose bottom leaves no room for the end, land too near over the levels.
		int needed = p - 3 * DepthsPlan.DROP - 3 - Heights.BOTTOM;
		PyramidShape shortWorld = new PyramidShape(new Start(origin, Direction.EAST, PyramidShape.variant(size, false, false, false, 1), 0x33C2L,
				PyramidShape.VERSION), terrain(registries, 140, Integer.MIN_VALUE, plains, needed + 1));
		if (shortWorld.depths().present() || !shortWorld.box().equals(v4.box())) {
			wrong.add("a short world kept depths or changed the box: " + shortWorld.box() + " / " + v4.box());
		}
		PyramidShape shallow = new PyramidShape(new Start(origin, Direction.EAST, PyramidShape.variant(size, false, false, false, 1), 0x33C2L,
				PyramidShape.VERSION), terrain(registries, p + 10, Integer.MIN_VALUE, plains, -64));
		if (shallow.depths().present()) {
			wrong.add("land 10 over the house kept depths");
		}
		PyramidShape full = shape(registries, size, false, 0x33C2L, Direction.EAST, 140, -64, PyramidShape.VERSION);
		Depths depths = full.depths();
		DepthsPlan plan = depths.plan();
		com.forzacode.a1016_02.world.sc2.kit.Interior inside = full.interior();
		for (House h : plan.houses()) {
			BlockPos middle = plan.pos(h.s0(), h.feet(), h.f0());
			BlockPos wall = plan.pos(h.s0() + 3, h.feet() + 1, h.f0() + 1);
			if (!inside.contains(middle) || !full.box().isInside(middle) || inside.contains(wall) && depths.houseOf(wall.getX(), wall.getY(), wall.getZ()) == null
					&& !depths.inside(wall.getX(), wall.getY(), wall.getZ())) {
				wrong.add(h.level() + " " + h.i() + " " + h.j() + " not inside");
			}
			if (depths.levelOf(middle.getX(), middle.getY(), middle.getZ()) != h.level()) {
				wrong.add(h.level() + " is " + depths.levelOf(middle.getX(), middle.getY(), middle.getZ()));
			}
		}
		for (Stair stair : plan.stairs()) {
			int[] c = stair.cells().get(stair.cells().size() / 2);
			BlockPos cell = plan.pos(c[0], c[2], c[1]);
			if (!inside.contains(cell) || depths.levelOf(cell.getX(), cell.getY(), cell.getZ()) != stair.from()) {
				wrong.add("stair " + stair.name() + " at " + cell.toShortString());
			}
		}
		int[] span = plan.hisTunnelSpan();
		BlockPos tunnel = plan.pos(plan.hisTunnelSides()[1], p + Level.L4.down, (span[0] + span[1]) / 2);
		if (!inside.contains(tunnel) || depths.levelOf(tunnel.getX(), tunnel.getY(), tunnel.getZ()) != Level.L4) {
			wrong.add("his tunnel not inside");
		}
		assertTrue(wrong.isEmpty(), "fit and inside: " + wrong);
	}
}
